// Command tunnel is the shared library libhometunnel.so of the Home App. See TunnelNative in the app.
package main

import "C"

import (
	"fmt"
	"sync"

	"github.com/HomeSmartMesh/home-console/android/tunnel/link"
)

var (
	mu      sync.Mutex
	current *link.Link
)

// homeStart returns "port password", or "!" and the problem.
//
//export homeStart
func homeStart(settings, address, target *C.char) *C.char {
	mu.Lock()
	defer mu.Unlock()
	if current != nil {
		current.Stop()
		current = nil
	}
	l, err := link.Start(C.GoString(settings), C.GoString(address), C.GoString(target))
	if err != nil {
		return C.CString("!" + err.Error())
	}
	current = l
	return C.CString(fmt.Sprintf("%d %s", l.Port(), l.Password()))
}

//export homeMove
func homeMove(settings *C.char) C.int {
	mu.Lock()
	defer mu.Unlock()
	if current == nil || current.Move(C.GoString(settings)) != nil {
		return 0
	}
	return 1
}

//export homeFailing
func homeFailing() C.int {
	mu.Lock()
	defer mu.Unlock()
	if current != nil && current.Failing() {
		return 1
	}
	return 0
}

//export homeStop
func homeStop() {
	mu.Lock()
	defer mu.Unlock()
	if current != nil {
		current.Stop()
		current = nil
	}
}

func main() {}
