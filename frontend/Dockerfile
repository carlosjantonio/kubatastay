# syntax=docker/dockerfile:1
# Kubata Stay web app, served by Caddy. The Caddyfile comes from the deployment (see deploy/test).

FROM node:22-slim AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
# Empty: the app calls the API on its own address (/api/...), which Caddy passes to the backend.
ARG VITE_API_URL=""
ENV VITE_API_URL=$VITE_API_URL
RUN npm run build

FROM caddy:2-alpine
COPY --from=build /src/dist /srv
