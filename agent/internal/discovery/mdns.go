package discovery

import (
	"context"
	"fmt"
	"io"
	"log"
	"net"
	"sort"
	"strconv"
	"time"

	"github.com/hashicorp/mdns"
)

const serviceType = "_backlogium._tcp"

type networkAddress struct {
	iface net.Interface
	ip    net.IP
}

func addresses() []networkAddress {
	interfaces, _ := net.Interfaces()
	var result []networkAddress
	for _, iface := range interfaces {
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, _ := iface.Addrs()
		for _, address := range addrs {
			n, ok := address.(*net.IPNet)
			if ok && n.IP.To4() != nil {
				result = append(result, networkAddress{iface, n.IP.To4()})
			}
		}
	}
	return result
}

func ManualAddresses(port int) []string {
	var result []string
	for _, address := range addresses() {
		result = append(result, net.JoinHostPort(address.ip.String(), strconv.Itoa(port)))
	}
	sort.Strings(result)
	return result
}

func Advertise(ctx context.Context, id, machineName string, port int, logger *log.Logger) {
	servers := make(map[string]*mdns.Server)
	defer func() {
		for _, server := range servers {
			_ = server.Shutdown()
		}
	}()
	ticker := time.NewTicker(15 * time.Second)
	defer ticker.Stop()
	// mDNS logging can include untrusted query text. Keep it out of the local log.
	quiet := log.New(io.Discard, "", 0)
	for {
		active := make(map[string]bool)
		for _, address := range addresses() {
			if address.iface.Flags&net.FlagMulticast == 0 {
				continue
			}
			key := fmt.Sprintf("%d/%s", address.iface.Index, address.ip)
			active[key] = true
			if servers[key] != nil {
				continue
			}
			name := "backlogium-" + id[:12]
			zone, err := mdns.NewMDNSService(
				"Backlogium "+id[:12], serviceType, "local.", name+".local.",
				port, []net.IP{address.ip}, []string{"id=" + id, "name=" + machineName},
			)
			if err == nil {
				servers[key], err = mdns.NewServer(&mdns.Config{Zone: zone, Iface: &address.iface, Logger: quiet})
			}
			if err != nil {
				delete(servers, key)
				logger.Printf("mDNS unavailable on %s: %v", address.iface.Name, err)
			} else {
				logger.Printf("mDNS responding on %s", address.iface.Name)
			}
		}
		for key, server := range servers {
			if !active[key] {
				_ = server.Shutdown()
				delete(servers, key)
			}
		}
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
		}
	}
}
