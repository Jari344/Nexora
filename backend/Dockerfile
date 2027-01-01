FROM node:22-alpine
WORKDIR /app
COPY package.json ./
COPY src ./src
RUN addgroup -S nexora && adduser -S nexora -G nexora
USER nexora
ENV PORT=8787
ENV HOST=0.0.0.0
EXPOSE 8787
CMD ["node", "src/server.mjs"]
