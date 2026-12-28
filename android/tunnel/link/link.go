// Package link reaches Silent's gateway through a WireGuard tunnel that lives inside this process.
//
// It needs no VPN permission and no network interface of Android. The app talks to it through an HTTP proxy
// on the loopback address, which forwards to the gateway and nowhere else.
package link

import (
	"bufio"
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/netip"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"golang.zx2c4.com/wireguard/conn"
	"golang.zx2c4.com/wireguard/device"
	"golang.zx2c4.com/wireguard/tun/netstack"
)

// Small enough for mobile networks and for a tunnel inside another VPN.
const mtu = 1280

const dialTimeout = 12 * time.Second

// User is the name the proxy expects beside the password.
const User = "home"

type Link struct {
	device   *device.Device
	net      *netstack.Net
	listener net.Listener
	target   netip.AddrPort
	login    string
	failing  atomic.Bool

	mu     sync.Mutex
	open   map[net.Conn]struct{}
	closed bool
}

// Start brings the tunnel up. Settings use WireGuard's own configuration protocol, address is the phone's in the tunnel.
func Start(settings, address, target string) (*Link, error) {
	own, err := netip.ParseAddr(address)
	if err != nil {
		return nil, errors.New("the address of the profile is not valid")
	}
	gateway, err := netip.ParseAddrPort(target)
	if err != nil {
		return nil, errors.New("the address of the gateway is not valid")
	}
	secret := make([]byte, 24)
	if _, err := rand.Read(secret); err != nil {
		return nil, err
	}
	tun, stack, err := netstack.CreateNetTUN([]netip.Addr{own}, nil, mtu)
	if err != nil {
		return nil, err
	}
	dev := device.NewDevice(tun, conn.NewDefaultBind(), device.NewLogger(device.LogLevelSilent, ""))
	if err := dev.IpcSet(settings); err != nil {
		dev.Close()
		// The error of the library can quote the settings, and they hold the key.
		return nil, errors.New("WireGuard refused the profile")
	}
	if err := dev.Up(); err != nil {
		dev.Close()
		return nil, fmt.Errorf("the tunnel did not start: %w", err)
	}
	listener, err := net.Listen("tcp4", "127.0.0.1:0")
	if err != nil {
		dev.Close()
		return nil, err
	}
	l := &Link{
		device: dev, net: stack, listener: listener, target: gateway,
		login: hex.EncodeToString(secret), open: map[net.Conn]struct{}{},
	}
	go l.accept()
	return l, nil
}

func (l *Link) Port() int { return l.listener.Addr().(*net.TCPAddr).Port }

func (l *Link) Password() string { return l.login }

// Failing tells whether the last attempt to reach the gateway got no answer.
func (l *Link) Failing() bool { return l.failing.Load() }

// Move takes new sockets after a change of network. Settings can name a new endpoint.
func (l *Link) Move(settings string) error {
	if err := l.device.IpcSet(settings); err != nil {
		return errors.New("WireGuard refused the new address")
	}
	return l.device.BindUpdate()
}

func (l *Link) Stop() {
	l.mu.Lock()
	if l.closed {
		l.mu.Unlock()
		return
	}
	l.closed = true
	for c := range l.open {
		c.Close()
	}
	l.mu.Unlock()
	l.listener.Close()
	l.device.Close()
}

func (l *Link) track(c net.Conn) bool {
	l.mu.Lock()
	defer l.mu.Unlock()
	if l.closed {
		return false
	}
	l.open[c] = struct{}{}
	return true
}

func (l *Link) release(c net.Conn) {
	c.Close()
	l.mu.Lock()
	delete(l.open, c)
	l.mu.Unlock()
}

func (l *Link) accept() {
	for {
		c, err := l.listener.Accept()
		if err != nil {
			return
		}
		if !l.track(c) {
			c.Close()
			return
		}
		go func() {
			defer l.release(c)
			l.serve(c)
		}()
	}
}

func (l *Link) allowed(r *http.Request) bool {
	kind, value, _ := strings.Cut(r.Header.Get("Proxy-Authorization"), " ")
	sent, err := base64.StdEncoding.DecodeString(value)
	return err == nil && strings.EqualFold(kind, "Basic") &&
		subtle.ConstantTimeCompare(sent, []byte(User+":"+l.login)) == 1
}

func answer(c net.Conn, status, headers string) {
	io.WriteString(c, "HTTP/1.1 "+status+"\r\n"+headers+"\r\n")
}

const empty = "Content-Length: 0\r\n"

func (l *Link) serve(c net.Conn) {
	c.SetReadDeadline(time.Now().Add(10 * time.Second))
	in := bufio.NewReader(c)
	// Android's client first asks without a password and repeats the request on the same connection.
	for try := 0; try < 3; try++ {
		r, err := http.ReadRequest(in)
		if err != nil {
			return
		}
		if r.Method != http.MethodConnect || r.Host != l.target.String() {
			answer(c, "403 Forbidden", empty+"Connection: close\r\n")
			return
		}
		if !l.allowed(r) {
			answer(c, "407 Proxy Authentication Required", "Proxy-Authenticate: Basic realm=\"home\"\r\n"+empty)
			continue
		}
		c.SetReadDeadline(time.Time{})
		l.forward(c, in)
		return
	}
}

func (l *Link) forward(c net.Conn, in io.Reader) {
	ctx, cancel := context.WithTimeout(context.Background(), dialTimeout)
	defer cancel()
	out, err := l.net.DialContextTCPAddrPort(ctx, l.target)
	l.failing.Store(err != nil)
	if err != nil {
		answer(c, "504 Gateway Timeout", empty+"Connection: close\r\n")
		return
	}
	if !l.track(out) {
		out.Close()
		return
	}
	defer l.release(out)
	answer(c, "200 Connection established", "")
	done := make(chan struct{})
	go func() {
		defer close(done)
		io.Copy(out, in)
		out.CloseWrite()
	}()
	io.Copy(c, out)
	// Silent has finished, so the app has nothing left to wait for.
	c.Close()
	<-done
}
