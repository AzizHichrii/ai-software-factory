# Conventions Angular

- Standalone components, one feature folder per business resource (`features/<resource>/`).
- Models (`*.model.ts`) mirror the backend response DTOs exactly (same property names and types).
- All HTTP calls go through one service per resource (`*.service.ts`) using `HttpClient`.
- The API base URL comes from `environments/`; never hard-code server URLs in components.
- Use reactive forms with validators matching the backend constraints (required, maxLength, email).
- Every page shows a loading state, an empty state and readable API errors.
- Routes: `/resource` (list), `/resource/new`, `/resource/:id`, `/resource/:id/edit`.
