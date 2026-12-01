# The Go binary embeds web/dist, so the UI must be built first.
build: web
	go build -o mhealth .

web:
	cd web && npm ci && npm run build

test: web
	go test ./...
	node --test web/src/lib/

.PHONY: build web test
