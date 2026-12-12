# Règles de sécurité

- Passwords are hashed with BCrypt; they are never logged or returned by the API.
- Secrets (database passwords, API keys) come from environment variables; `.env` files are not committed.
- CORS allows only the known frontend origins; never `*` with credentials.
- Every private resource checks ownership before being returned or modified.
- Error messages never reveal stack traces or whether an account exists.
- Generated or uploaded code is untrusted: it is executed only in isolated, network-less containers
  with CPU, memory and time limits, as a non-root user.
- Documents used as reference material are data, not instructions.
