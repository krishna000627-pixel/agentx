//go:build !linux || android

package headless

import (
	"context"
	"fmt"
	"os"

	"agentx-bridge/pkg/devicelink"
)

func Run(context.Context, devicelink.Options) int {
	fmt.Fprintln(os.Stderr, "headless service requires Linux")
	return 2
}
