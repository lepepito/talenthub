# Site carrière : pages rendues côté serveur par Node.
FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
COPY apps/careers/package.json apps/careers/
COPY apps/recruiter/package.json apps/recruiter/
RUN npm ci
COPY . .
RUN npm run build -w @talenthub/careers

FROM node:22-alpine
ENV NODE_ENV=production
WORKDIR /srv
COPY package.json package-lock.json ./
COPY apps/careers/package.json apps/careers/
COPY apps/recruiter/package.json apps/recruiter/
RUN npm ci --omit=dev --workspace @talenthub/careers && npm cache clean --force
COPY --from=build /src/apps/careers/build apps/careers/build
COPY apps/careers/server.js apps/careers/
WORKDIR /srv/apps/careers
USER node
EXPOSE 3001
CMD ["node", "server.js"]
