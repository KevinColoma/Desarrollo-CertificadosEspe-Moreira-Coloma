# SIGI Certificados - Frontend

Angular 17 host and `modules/certificados` feature module.

Phase 2C uses the local Spring Boot mock session. See the
[Phase 2C report](../docs/tesis/cierre_fase_2c.md) for backend setup and the
manual verification procedure.

## Commands

With Node.js 20, from `frontend/`:

```bash
npm ci
npm start
npm run build
npm test -- --watch=false --browsers=ChromeHeadless
```

Open `http://127.0.0.1:4200/#/login` with the backend's mock profile running on
the same machine. The Angular development server binds to `127.0.0.1` and
forwards `/api/v1.0` to `http://127.0.0.1:8080` through `proxy.conf.json`,
preserving the browser's host. Keep both servers on loopback. Set `CHROME_BIN`
if the Chromium-compatible browser used for Karma is not detected.
