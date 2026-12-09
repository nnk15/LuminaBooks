FROM node:22-alpine AS build
WORKDIR /source
COPY package.json package-lock.json ./
# The lockfile includes the platform binaries used by Vite and Tailwind.
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts --no-audit --no-fund
COPY . .
RUN npm run lint && npm run build

FROM nginx:1.28-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /source/dist/ /usr/share/nginx/html/
