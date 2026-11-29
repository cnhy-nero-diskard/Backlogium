package steam

import (
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
)

type Installed struct {
	AppID     uint32 `json:"appId"`
	SizeBytes int64  `json:"sizeBytes"`
}

const (
	stateUninstalled    = 1 << 0
	stateFullyInstalled = 1 << 2
)

// Scan returns a complete snapshot or an error. The empty snapshot encodes as [].
func Scan(steamPath string) ([]Installed, error) {
	roots, err := libraries(steamPath)
	if err != nil {
		return nil, err
	}
	games := make(map[uint32]Installed)
	for _, root := range roots {
		steamapps := filepath.Join(root, "steamapps")
		files, err := os.ReadDir(steamapps)
		if err != nil {
			return nil, err
		}
		for _, file := range files {
			name := strings.ToLower(file.Name())
			if !strings.HasPrefix(name, "appmanifest_") || !strings.HasSuffix(name, ".acf") {
				continue
			}
			game, fullyInstalled, err := manifest(filepath.Join(steamapps, file.Name()), name)
			if err != nil {
				return nil, err
			}
			if !fullyInstalled {
				continue
			}
			if previous, found := games[game.AppID]; !found || game.SizeBytes > previous.SizeBytes {
				games[game.AppID] = game
			}
		}
	}
	result := make([]Installed, 0, len(games))
	for _, game := range games {
		result = append(result, game)
	}
	sort.Slice(result, func(i, j int) bool { return result[i].AppID < result[j].AppID })
	return result, nil
}

func libraries(steamPath string) ([]string, error) {
	path := filepath.Join(steamPath, "steamapps", "libraryfolders.vdf")
	root, err := readVDF(path)
	if err != nil {
		return nil, err
	}
	if !strings.EqualFold(root.key, "libraryfolders") || len(root.children) == 0 {
		return nil, fmt.Errorf("%s: unrecognised libraryfolders", path)
	}
	steamPath = filepath.Clean(steamPath)
	roots := []string{steamPath}
	slots := make(map[uint64]bool)
	paths := map[string]bool{steamPath: true}
	for _, child := range root.children {
		if child.children == nil && (strings.EqualFold(child.key, "TimeNextStatsReport") ||
			strings.EqualFold(child.key, "ContentStatsID")) {
			continue
		}
		slot, err := strconv.ParseUint(child.key, 10, 64)
		if err != nil || slots[slot] {
			return nil, fmt.Errorf("%s: invalid library slot %q", path, child.key)
		}
		slots[slot] = true
		library := child.text
		if child.children != nil {
			library, err = child.value("path")
		}
		if err != nil || !filepath.IsAbs(library) {
			return nil, fmt.Errorf("%s: invalid path for library slot %q", path, child.key)
		}
		library = filepath.Clean(library)
		if !paths[library] {
			roots = append(roots, library)
			paths[library] = true
		}
	}
	if len(slots) == 0 {
		return nil, fmt.Errorf("%s: no library slots", path)
	}
	return roots, nil
}

func manifest(path, name string) (Installed, bool, error) {
	root, err := readVDF(path)
	if err != nil {
		return Installed{}, false, err
	}
	appID, idErr := root.value("appid")
	size, sizeErr := root.value("SizeOnDisk")
	state, stateErr := root.value("StateFlags")
	id, idParseErr := strconv.ParseUint(appID, 10, 32)
	filenameID := strings.TrimSuffix(strings.TrimPrefix(name, "appmanifest_"), ".acf")
	expectedID, filenameErr := strconv.ParseUint(filenameID, 10, 32)
	bytes, bytesErr := strconv.ParseInt(size, 10, 64)
	flags, flagsErr := strconv.ParseUint(state, 10, 32)
	if !strings.EqualFold(root.key, "AppState") || idErr != nil || sizeErr != nil ||
		stateErr != nil || idParseErr != nil || filenameErr != nil || id == 0 || id != expectedID ||
		bytesErr != nil || bytes < 0 || flagsErr != nil {
		return Installed{}, false, fmt.Errorf("%s: invalid installation record", path)
	}
	if flags&stateFullyInstalled == 0 || flags&stateUninstalled != 0 {
		return Installed{}, false, nil
	}
	return Installed{AppID: uint32(id), SizeBytes: bytes}, true, nil
}
