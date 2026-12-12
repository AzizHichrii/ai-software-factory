# Sandbox image for generated Angular projects: dependencies are installed at build time so the
# generated frontend can be built OFFLINE (the sandbox has no network). Keep package.json in sync with
# FrontendGenerator.PACKAGE_JSON_DEPENDENCIES.
FROM node:22-slim
RUN mkdir -p /opt/deps /work && chown -R node:node /opt/deps /work
USER node
WORKDIR /opt/deps
COPY --chown=node:node package.json .
RUN npm install --no-audit --no-fund && npm cache clean --force
ENV NG_CLI_ANALYTICS=false
WORKDIR /work
