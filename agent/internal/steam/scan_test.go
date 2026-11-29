package steam

import (
	"fmt"
	"os"
	"path/filepath"
	"slices"
	"testing"
)

const installedGame = `"AppState" {
	"appid" "42"
	"SizeOnDisk" "123456"
	"StateFlags" "4"
	"InstallDir" "A \"quoted\" title"
}`

func TestScan(t *testing.T) {
	tests := []struct {
		name  string
		setup func(t *testing.T, primary string)
		want  []Installed
	}{
		{"empty library", func(t *testing.T, primary string) {}, []Installed{}},
		{"malformed manifest", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", `"AppState" { "appid" "42"`)
		}, nil},
		{"missing state flags", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", `"AppState" { "appid" "42" "SizeOnDisk" "0" }`)
		}, nil},
		{"invalid state flags", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", `"AppState" { "appid" "42" "SizeOnDisk" "0" "StateFlags" "unknown" }`)
		}, nil},
		{"mismatched manifest", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_43.acf", installedGame)
		}, nil},
		{"fresh download is not installed", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", `"AppState" { "appid" "42" "SizeOnDisk" "0" "StateFlags" "1026" }`)
		}, []Installed{}},
		{"paused download is not installed", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", `"AppState" { "appid" "42" "SizeOnDisk" "0" "StateFlags" "514" }`)
		}, []Installed{}},
		{"uninstalled record is not installed", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", `"AppState" { "appid" "42" "SizeOnDisk" "0" "StateFlags" "1" }`)
		}, []Installed{}},
		{"fully installed during update remains installed", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", `"AppState" { "appid" "42" "SizeOnDisk" "123456" "StateFlags" "1030" }`)
		}, []Installed{{42, 123456}}},
		{"unknown library shape", func(t *testing.T, primary string) {
			writeFixture(t, primary, "libraryfolders.vdf", `"libraryfolders" { "volumes" {} }`)
		}, nil},
		{"missing secondary library", func(t *testing.T, primary string) {
			writeFixture(t, primary, "appmanifest_42.acf", installedGame)
			writeFixture(t, primary, "libraryfolders.vdf", fmt.Sprintf(`"libraryfolders" { "0" { "path" %q } "1" { "path" %q } }`, primary, filepath.Join(primary, "offline")))
		}, nil},
		{"multiple libraries", func(t *testing.T, primary string) {
			secondary := t.TempDir()
			writeFixture(t, primary, "appmanifest_7.acf", `"AppState" { "appid" "7" "SizeOnDisk" "0" "StateFlags" "4" }`)
			writeFixture(t, secondary, "appmanifest_42.acf", installedGame)
			writeFixture(t, primary, "libraryfolders.vdf", fmt.Sprintf(`"LibraryFolders" { "TimeNextStatsReport" "0" "1" %q }`, secondary))
		}, []Installed{{7, 0}, {42, 123456}}},
	}
	for _, test := range tests {
		t.Run(test.name, func(t *testing.T) {
			primary := t.TempDir()
			writeFixture(t, primary, "libraryfolders.vdf", fmt.Sprintf(`"libraryfolders" { "0" { "path" %q "apps" {} } }`, primary))
			test.setup(t, primary)
			got, err := Scan(primary)
			if test.want == nil {
				if err == nil || got != nil {
					t.Fatalf("expected failure without a partial report, got %v, %v", got, err)
				}
			} else if err != nil || got == nil || !slices.Equal(got, test.want) {
				t.Fatalf("Scan = %v, %v, want %v", got, err, test.want)
			}
		})
	}
}

func TestScanDropsRemovedManifest(t *testing.T) {
	root := t.TempDir()
	writeFixture(t, root, "libraryfolders.vdf", fmt.Sprintf(`"libraryfolders" { "0" { "path" %q "apps" {} } }`, root))
	writeFixture(t, root, "appmanifest_42.acf", installedGame)

	if got, err := Scan(root); err != nil || !slices.Equal(got, []Installed{{42, 123456}}) {
		t.Fatalf("Scan before removal = %v, %v", got, err)
	}
	if err := os.Remove(filepath.Join(root, "steamapps", "appmanifest_42.acf")); err != nil {
		t.Fatal(err)
	}
	if got, err := Scan(root); err != nil || got == nil || len(got) != 0 {
		t.Fatalf("Scan after removal = %v, %v, want an empty complete snapshot", got, err)
	}
}

func writeFixture(t *testing.T, root, name, body string) {
	t.Helper()
	steamapps := filepath.Join(root, "steamapps")
	if err := os.MkdirAll(steamapps, 0700); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(steamapps, name), []byte(body), 0600); err != nil {
		t.Fatal(err)
	}
}
