package libcore

import (
	"testing"

	C "github.com/sagernet/sing-box/constant"
	"github.com/sagernet/sing-box/option"
)

func TestMasqueClientEndpoint(t *testing.T) {
	const config = `{"endpoints":[{"type":"masque-client","tag":"warp","server":"192.0.2.3","server_port":443,
		"version":3,"tls":{"enabled":true,"server_name":"example.org"},"on_demand":true,
		"address":["10.1.1.2/32"],"headers":{"Host":"cloudflareaccess.com:443","cf-connect-proto":"cf-connect-ip","User-Agent":""},
		"protocol":"cf-connect-ip","path":"/","http2_connect_mode":"plain","disable_capsule_context_id":true}],
		"outbounds":[{"type":"selector","tag":"proxy","outbounds":["warp"]}],"route":{"final":"proxy"}}`
	_, o, err := parseCandidate(config)
	if err != nil {
		t.Fatal(err)
	}
	client, ok := o.Endpoints[0].Options.(*option.MASQUEClientEndpointOptions)
	if !ok || client.ServerPort != 443 || client.Version != 3 || !client.OnDemand || client.TLS.ServerName != "example.org" {
		t.Fatal("client settings lost")
	}
	if client.Protocol != "cf-connect-ip" || client.HTTP2ConnectMode != "plain" || !client.DisableCapsuleContextID {
		t.Fatal("CONNECT-IP options lost")
	}
	if _, ok := nekoboxAndroidEndpointRegistry().CreateOptions(C.TypeMASQUEServer); ok {
		t.Fatal("server must not be enabled")
	}
	instance, err := checkConfig(config)
	if err != nil {
		t.Fatal(err)
	}
	defer instance.Close()
}
