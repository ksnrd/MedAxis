# MedAxis React frontend

This is the new React frontend being introduced alongside the existing production frontend.

## Stack
- React 18 + TypeScript
- Vite
- Material UI
- React Router
- Axios

## Local development

Requirements: Node.js 20 LTS and npm.

```bash
cd frontend
npm install
npm run dev
```

Vite proxies `/api` requests to `http://localhost:8080` during development. Start the existing Spring Boot backend separately.

## Production build

```bash
npm run build
```

The build is written to `frontend/dist`. The current Nginx production frontend remains unchanged until React module parity and deployment are explicitly completed.

## Migration approach

Migrate one module at a time. Keep existing Spring Boot endpoints, authentication contract, database schema and the current frontend available until each React module has been verified.
