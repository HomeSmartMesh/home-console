package link

import (
	"bufio"
	"crypto/ecdh"
	"crypto/rand"
	"encoding/base64"
	"encoding/hex"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/netip"
	"strings"
	"testing"
	"time"

	"golang.zx2c4.com/wireguard/conn"
	"golang.zx2c4.com/wireguard/device"
	"golang.zx2c4.com/wireguard/tun/netstack"
)

const gateway = "10.0.0.91:8443"
const phone = "10.200.200.7"

type pair struct{ private, public string }

func keys(t *testing.T) pair {
	k, err := ecdh.X25519().GenerateKey(rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	return pair{hex.EncodeToString(k.Bytes()), hex.EncodeToString(k.PublicKey().Bytes())}
}

// home stands for the router and Silent: a WireGuard server with an echo service behind it.
type home struct {
	dev  *device.Device
	keys pair
}

func freePort(t *testing.T) int {
	c, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	return c.LocalAddr().(*net.UDPAddr).Port
}

func newHome(t *testing.T, port int, client pair) *home {
	k := keys(t)
	tun, stack, err := netstack.CreateNetTUN([]netip.Addr{netip.MustParseAddr("10.0.0.91")}, nil, 1420)
	if err != nil {
		t.Fatal(err)
	}
	dev := device.NewDevice(tun, conn.NewDefaultBind(), device.NewLogger(device.LogLevelSilent, ""))
	if err := dev.IpcSet(fmt.Sprintf("private_key=%s\nlisten_port=%d\npublic_key=%s\nallowed_ip=%s/32\n",
		k.private, port, client.public, phone)); err != nil {
		t.Fatal(err)
	}
	if err := dev.Up(); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(dev.Close)
	listener, err := stack.ListenTCPAddrPort(netip.MustParseAddrPort(gateway))
	if err != nil {
		t.Fatal(err)
	}
	go func() {
		for {
			c, err := listener.Accept()
			if err != nil {
				return
			}
			go func() { defer c.Close(); io.Copy(c, c) }()
		}
	}()
	return &home{dev, k}
}

func start(t *testing.T, h *home, client pair, port int) *Link {
	l, err := Start(fmt.Sprintf("private_key=%s\npublic_key=%s\nallowed_ip=10.0.0.0/24\nendpoint=127.0.0.1:%d\n",
		client.private, h.keys.public, port), phone, gateway)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(l.Stop)
	return l
}

func connect(t *testing.T, l *Link, c net.Conn, in *bufio.Reader, target, password string) *http.Response {
	login := ""
	if password != "" {
		login = "Proxy-Authorization: Basic " + base64.StdEncoding.EncodeToString([]byte(User+":"+password)) + "\r\n"
	}
	fmt.Fprintf(c, "CONNECT %s HTTP/1.1\r\nHost: %s\r\n%s\r\n", target, target, login)
	r, err := http.ReadResponse(in, &http.Request{Method: "CONNECT"})
	if err != nil {
		t.Fatal(err)
	}
	return r
}

// echo sends size bytes to Silent and checks that they come back.
func echo(t *testing.T, l *Link, size int, wait time.Duration) error {
	c, err := net.Dial("tcp4", fmt.Sprintf("127.0.0.1:%d", l.Port()))
	if err != nil {
		return err
	}
	defer c.Close()
	c.SetDeadline(time.Now().Add(wait))
	in := bufio.NewReader(c)
	login := base64.StdEncoding.EncodeToString([]byte(User + ":" + l.Password()))
	fmt.Fprintf(c, "CONNECT %s HTTP/1.1\r\nHost: %s\r\nProxy-Authorization: Basic %s\r\n\r\n", gateway, gateway, login)
	r, err := http.ReadResponse(in, &http.Request{Method: "CONNECT"})
	if err != nil {
		return err
	}
	if r.StatusCode != 200 {
		return fmt.Errorf("status %d", r.StatusCode)
	}
	data := make([]byte, size)
	rand.Read(data)
	go c.Write(data)
	back := make([]byte, size)
	if _, err := io.ReadFull(in, back); err != nil {
		return err
	}
	if string(back) != string(data) {
		return fmt.Errorf("other bytes came back")
	}
	return nil
}

func TestReachesSilentThroughTheTunnel(t *testing.T) {
	client, port := keys(t), freePort(t)
	h := newHome(t, port, client)
	began := time.Now()
	l := start(t, h, client, port)
	if err := echo(t, l, 100, 10*time.Second); err != nil {
		t.Fatal(err)
	}
	t.Logf("first answer after %v", time.Since(began))
	began = time.Now()
	if err := echo(t, l, 8<<20, 40*time.Second); err != nil {
		t.Fatal(err)
	}
	t.Logf("8 MB both ways in %v", time.Since(began))
	if l.Failing() {
		t.Fatal("reported as failing")
	}
}

func TestProxyAsksForThePasswordAndKeepsTheConnection(t *testing.T) {
	client, port := keys(t), freePort(t)
	l := start(t, newHome(t, port, client), client, port)
	c, err := net.Dial("tcp4", fmt.Sprintf("127.0.0.1:%d", l.Port()))
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	c.SetDeadline(time.Now().Add(10 * time.Second))
	in := bufio.NewReader(c)
	if r := connect(t, l, c, in, gateway, ""); r.StatusCode != 407 || !strings.HasPrefix(r.Header.Get("Proxy-Authenticate"), "Basic") {
		t.Fatalf("without a password: %d", r.StatusCode)
	}
	if r := connect(t, l, c, in, gateway, "wrong"); r.StatusCode != 407 {
		t.Fatalf("wrong password: %d", r.StatusCode)
	}
	if r := connect(t, l, c, in, gateway, l.Password()); r.StatusCode != 200 {
		t.Fatalf("right password: %d", r.StatusCode)
	}
}

func TestProxyGoesNowhereElse(t *testing.T) {
	client, port := keys(t), freePort(t)
	l := start(t, newHome(t, port, client), client, port)
	for _, target := range []string{"10.0.0.1:80", "10.0.0.91:22", "example.com:443"} {
		c, err := net.Dial("tcp4", fmt.Sprintf("127.0.0.1:%d", l.Port()))
		if err != nil {
			t.Fatal(err)
		}
		if r := connect(t, l, c, bufio.NewReader(c), target, l.Password()); r.StatusCode != 403 {
			t.Fatalf("%s: %d", target, r.StatusCode)
		}
		c.Close()
	}
}

func TestFollowsANewAddressOfTheHome(t *testing.T) {
	client, port, next := keys(t), freePort(t), freePort(t)
	h := newHome(t, port, client)
	l := start(t, h, client, port)
	if err := echo(t, l, 100, 10*time.Second); err != nil {
		t.Fatal(err)
	}
	if err := h.dev.IpcSet(fmt.Sprintf("listen_port=%d\n", next)); err != nil {
		t.Fatal(err)
	}
	if err := echo(t, l, 100, 20*time.Second); err == nil {
		t.Fatal("the old address still answers")
	}
	if !l.Failing() {
		t.Fatal("not reported as failing")
	}
	if err := l.Move(fmt.Sprintf("public_key=%s\nupdate_only=true\nendpoint=127.0.0.1:%d\n", h.keys.public, next)); err != nil {
		t.Fatal(err)
	}
	began := time.Now()
	if err := echo(t, l, 100, 20*time.Second); err != nil {
		t.Fatal(err)
	}
	t.Logf("back after %v", time.Since(began))
}

// The phone's WireGuard app and the Home App hold the same profile. Only one of them is on at a time.
func TestOneProfileTakenOverInTurn(t *testing.T) {
	client, port := keys(t), freePort(t)
	h := newHome(t, port, client)
	for turn := 0; turn < 6; turn++ {
		l := start(t, h, client, port)
		began := time.Now()
		if err := echo(t, l, 100_000, 20*time.Second); err != nil {
			t.Fatalf("turn %d: %v", turn, err)
		}
		t.Logf("turn %d answered after %v", turn, time.Since(began))
		l.Stop()
	}
}

// The first connection is still up, but quiet, when the second takes over, as in the moment of switching.
func TestOneProfileTakenOverBeforeTheOtherStops(t *testing.T) {
	client, port := keys(t), freePort(t)
	h := newHome(t, port, client)
	first := start(t, h, client, port)
	if err := echo(t, first, 100, 10*time.Second); err != nil {
		t.Fatal(err)
	}
	second := start(t, h, client, port)
	began := time.Now()
	if err := echo(t, second, 100_000, 20*time.Second); err != nil {
		t.Fatal(err)
	}
	t.Logf("second answered after %v", time.Since(began))
	began = time.Now()
	t.Logf("both in use, first again: %v after %v", echo(t, first, 100, 20*time.Second), time.Since(began))
	first.Stop()
	began = time.Now()
	t.Logf("first stopped, second: %v after %v", echo(t, second, 100, 25*time.Second), time.Since(began))
}

func TestStopEndsOpenConnections(t *testing.T) {
	client, port := keys(t), freePort(t)
	l := start(t, newHome(t, port, client), client, port)
	c, err := net.Dial("tcp4", fmt.Sprintf("127.0.0.1:%d", l.Port()))
	if err != nil {
		t.Fatal(err)
	}
	c.SetDeadline(time.Now().Add(10 * time.Second))
	in := bufio.NewReader(c)
	connect(t, l, c, in, gateway, l.Password())
	l.Stop()
	if _, err := in.ReadByte(); err == nil {
		t.Fatal("still open")
	}
	if _, err := Start("private_key=xyz\n", phone, gateway); err == nil || strings.Contains(err.Error(), "xyz") {
		t.Fatalf("bad profile: %v", err)
	}
}
