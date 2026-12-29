FROM node:22-alpine
WORKDIR /app
COPY package.json ./
COPY src ./src
ENV PORT=8080
ENV DEV_MODE=false
EXPOSE 8080
CMD ["node", "--experimental-strip-types", "src/server.ts"]
