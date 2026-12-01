# 1) Build the Svelte UI
FROM node:24-alpine AS web
WORKDIR /src/web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

# 2) Build a static Go binary with the UI embedded (pure-Go SQLite, so CGO is off)
FROM golang:1.27-alpine AS go
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY *.go ./
COPY --from=web /src/web/dist ./web/dist
RUN CGO_ENABLED=0 go build -trimpath -ldflags="-s -w" -o /mhealth . && mkdir /data

# 3) Nothing but the binary
FROM scratch
COPY --from=go /mhealth /mhealth
COPY --from=go --chown=65534:65534 /data /data
USER 65534:65534
ENV DB_PATH=/data/mhealth.db PORT=8080
VOLUME /data
EXPOSE 8080
ENTRYPOINT ["/mhealth"]
