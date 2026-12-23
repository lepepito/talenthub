# Espace recruteur : compilation avec Node, puis fichiers statiques servis par nginx.
FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
COPY apps/recruiter/package.json apps/recruiter/
COPY apps/careers/package.json apps/careers/
RUN npm ci
COPY . .
RUN npm run build -w @talenthub/recruiter

FROM nginx:1.30-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/apps/recruiter/dist /usr/share/nginx/html
