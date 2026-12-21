# Stage 1: build the Angular app.
FROM node:lts AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npx ng build

# Stage 2: Caddy serves the files and forwards /api to the backend (Caddyfile is mounted by compose).
FROM caddy:2
COPY --from=build /src/dist/frontend/browser /srv
