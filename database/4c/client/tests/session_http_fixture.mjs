/**
 * Archivo: session_http_fixture.mjs. Modulo certificados.
 * Doble HTTP sin persistencia ni JDBC para probar Angular y el consumidor E.
 * Cookies/CSRF aleatorios solo en memoria; evidencias exclusivamente booleanas.
 */
import { createServer } from 'node:http';
import { randomUUID } from 'node:crypto';

export async function sessionFixture(port = 18087) {
  const sessions = new Map();
  const state = { events: [], posts: 0, logouts: 0, mode: 'register', expire: false, owned: true,
    request: null, requests: null, contextDelay: 0, contexts: 0, expireAtContext: 0, rejectCsrf: false, rejectLogin: false };
  const permissions = ['VIEW_OWN_CONTEXT', 'VIEW_OWN_PARTICIPATIONS', 'VIEW_OWN_INTERNAL_REQUESTS'];
  const summary = { participationId: 8, name: 'Libro ficticio 4C', category: 'LIBRO',
    participationStatus: 'REGISTRADA', startDate: null, endDate: null,
    functions: ['Autora'], directProjectStatus: null };
  const detail = { ...summary, observation: 'LAB4C-NEW', functions: [{ name: 'Autora', description: null }],
    relatedProjects: [], directProject: null,
    activity: { activityId: 1, name: summary.name, description: null, categoryDetails: null } };
  const server = createServer(async (req, res) => {
    const path = new URL(req.url, 'http://127.0.0.1').pathname;
    const cookie = (req.headers.cookie || '').split(';').map(x => x.trim())
      .find(x => x.startsWith('SIGI4C_ORACLE_LAB_SESSION='))?.split('=')[1];
    let session = sessions.get(cookie);
    const event = { order: state.events.length + 1, method: req.method, path,
      issuedOnly: new URL(req.url, 'http://127.0.0.1').searchParams.get('issuedOnly') === 'true',
      cookiePresent: !!cookie, authenticated: !!session?.alias,
      csrfPresent: !!req.headers['x-xsrf-token'], originPresent: !!req.headers.origin };
    state.events.push(event);
    const send = (status, body) => {
      event.status = status; res.writeHead(status, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
      res.end(body === undefined ? undefined : JSON.stringify(body));
    };
    const newSession = alias => {
      const id = randomUUID();
      session = { alias, csrf: randomUUID() };
      sessions.set(id, session);
      res.setHeader('Set-Cookie', `SIGI4C_ORACLE_LAB_SESSION=${id}; Path=/; HttpOnly; SameSite=Strict`);
    };
    let raw = '';
    for await (const chunk of req) raw += chunk;
    const body = raw ? JSON.parse(raw) : null;
    if (req.method === 'POST' && path === '/api/v1.0/private/me/certificate-requests') state.posts++;
    if (path === '/api/v1.0/dev/mock/csrf') {
      if (!session) newSession(null);
      return send(200, { headerName: 'X-XSRF-TOKEN', token: session.csrf });
    }
    if (req.method !== 'GET' && (!session || req.headers['x-xsrf-token'] !== session.csrf || state.rejectCsrf)) return send(403);
    if (path === '/api/v1.0/dev/mock/session') {
      if (req.method === 'POST') {
        if (state.rejectLogin || body?.alias !== 'lab-docente-a') return send(401);
        sessions.delete(cookie); newSession(body.alias); return send(204);
      }
      if (req.method === 'DELETE') {
        state.logouts++; sessions.delete(cookie); return send(204);
      }
    }
    if (path === '/api/v1.0/private/me' && session?.alias) {
      state.contexts++;
      if (state.expireAtContext && state.contexts === state.expireAtContext) state.expire = true;
    }
    if (state.expire) { sessions.clear(); session = null; }
    if (!session?.alias) return send(401);
    if (path === '/api/v1.0/private/me') {
      if (state.contextDelay) await new Promise(resolve => setTimeout(resolve, state.contextDelay));
      return send(200, { username: session.alias, displayName: 'LAB4C-DOC-A', roles: ['DOCENTE'],
        permissions: [...permissions, ...(state.mode === 'register' ? ['CREATE_OWN_INTERNAL_REQUEST'] : [])] });
    }
    if (path === '/api/v1.0/private/me/participations') {
      return send(200, { items: [summary], page: 0, size: 10, totalElements: 1, totalPages: 1 });
    }
    if (path === '/api/v1.0/private/me/participations/8') return send(state.owned ? 200 : 404, state.owned ? detail : undefined);
    if (path === '/api/v1.0/private/me/certificate-requests') {
      if (req.method === 'POST') {
        if (state.mode !== 'register') return send(403);
        if (!state.owned) return send(404);
        if (JSON.stringify(body) !== '{"participationId":8}') return send(400);
        state.request = { requestId: 9001, participationId: 8, status: 'REGISTRADA',
          requestedAt: '2026-12-03T12:00:00-05:00', certificate: null };
        res.setHeader('Location', '/api/v1.0/private/me/certificate-requests/9001');
        return send(201, state.request);
      }
      const params = new URL(req.url, 'http://127.0.0.1').searchParams;
      let items = state.requests || (state.request ? [state.request] : []);
      if (params.get('issuedOnly') === 'true') items = items.filter(item => item.status === 'EMITIDA');
      if (params.has('participationId')) items = items.filter(item => item.participationId === Number(params.get('participationId')));
      const page = Number(params.get('page') || 0), size = Number(params.get('size') || 20);
      return send(200, { items: items.slice(page * size, (page + 1) * size), page, size,
        totalElements: items.length, totalPages: Math.ceil(items.length / size) });
    }
    if (req.method === 'GET' && state.request
        && path === '/api/v1.0/private/me/certificate-requests/' + state.request.requestId) {
      return send(200, state.request);
    }
    const detail = state.requests?.find(item => path === '/api/v1.0/private/me/certificate-requests/' + item.requestId);
    if (req.method === 'GET' && detail) return send(200, detail);
    return send(404);
  });
  await new Promise((resolve, reject) => { server.once('error', reject); server.listen(port, '127.0.0.1', resolve); });
  return { state, reset() { sessions.clear(); Object.assign(state, { events: [], posts: 0, logouts: 0,
    mode: 'register', expire: false, owned: true, request: null, requests: null, contextDelay: 0,
    contexts: 0, expireAtContext: 0, rejectCsrf: false, rejectLogin: false }); },
    async close() { server.closeAllConnections(); await new Promise(resolve => server.close(resolve)); } };
}
