package steam

import (
	"fmt"
	"io"
	"os"
	"strings"
	"unicode/utf8"
)

type field struct {
	key, text string
	children  []field
}

func readVDF(path string) (field, error) {
	file, err := os.Open(path)
	if err != nil {
		return field{}, err
	}
	defer file.Close()

	const maxVDF = 16 << 20
	data, err := io.ReadAll(io.LimitReader(file, maxVDF+1))
	if err != nil {
		return field{}, err
	}
	if len(data) > maxVDF || !utf8.Valid(data) {
		return field{}, fmt.Errorf("%s: invalid VDF size or encoding", path)
	}
	parser := vdfParser{remaining: strings.TrimPrefix(string(data), "\uFEFF")}
	root, err := parser.fields(false, 0)
	if err != nil {
		return field{}, fmt.Errorf("%s: %w", path, err)
	}
	if len(root) != 1 || root[0].children == nil {
		return field{}, fmt.Errorf("%s: expected one root object", path)
	}
	return root[0], nil
}

type vdfParser struct{ remaining string }

func (p *vdfParser) skipSpace() {
	for {
		p.remaining = strings.TrimLeft(p.remaining, " \t\r\n")
		if !strings.HasPrefix(p.remaining, "//") {
			return
		}
		_, p.remaining, _ = strings.Cut(p.remaining, "\n")
	}
}

func (p *vdfParser) quoted() (string, error) {
	if !strings.HasPrefix(p.remaining, `"`) {
		return "", fmt.Errorf("expected a quoted string")
	}
	var value strings.Builder
	for i := 1; i < len(p.remaining); i++ {
		c := p.remaining[i]
		switch c {
		case '"':
			p.remaining = p.remaining[i+1:]
			return value.String(), nil
		case '\\':
			if i+1 < len(p.remaining) && (p.remaining[i+1] == '\\' || p.remaining[i+1] == '"') {
				i++
				c = p.remaining[i]
			}
		case '\r', '\n', 0:
			return "", fmt.Errorf("invalid character in quoted string")
		}
		value.WriteByte(c)
	}
	return "", fmt.Errorf("unterminated quoted string")
}

func (p *vdfParser) fields(inside bool, depth int) ([]field, error) {
	if depth > 32 {
		return nil, fmt.Errorf("objects nested too deeply")
	}
	fields := []field{}
	for {
		p.skipSpace()
		if p.remaining == "" && !inside {
			return fields, nil
		}
		if inside && strings.HasPrefix(p.remaining, "}") {
			p.remaining = p.remaining[1:]
			return fields, nil
		}
		key, err := p.quoted()
		if err != nil {
			return nil, err
		}
		p.skipSpace()
		item := field{key: key}
		if strings.HasPrefix(p.remaining, "{") {
			p.remaining = p.remaining[1:]
			item.children, err = p.fields(true, depth+1)
		} else {
			item.text, err = p.quoted()
		}
		if err != nil {
			return nil, err
		}
		fields = append(fields, item)
	}
}

func (f field) value(key string) (string, error) {
	var match *field
	for i := range f.children {
		child := &f.children[i]
		if strings.EqualFold(child.key, key) {
			if match != nil || child.children != nil {
				return "", fmt.Errorf("invalid or duplicate %q", key)
			}
			match = child
		}
	}
	if match == nil || match.text == "" {
		return "", fmt.Errorf("missing %q", key)
	}
	return match.text, nil
}
