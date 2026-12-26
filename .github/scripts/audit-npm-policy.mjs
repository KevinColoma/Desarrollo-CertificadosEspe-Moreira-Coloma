#!/usr/bin/env node
/**
 * Archivo: audit-npm-policy.mjs. Modulo: CI.
 * Aplica la politica de auditoria npm: bloquea solo vulnerabilidades corregibles dentro del rango actual;
 * las que requieren un salto de version mayor (o no tienen correccion) se reportan como advertencias.
 */
import { appendFileSync, existsSync, readFileSync, writeFileSync } from 'node:fs';

const [reportPath = 'npm-audit-report.json', policyPath = 'npm-audit-policy.json'] = process.argv.slice(2);

if (!existsSync(reportPath)) {
  console.error(`No existe el reporte de auditoria: ${reportPath}`);
  process.exit(1);
}

let report;
try {
  report = JSON.parse(readFileSync(reportPath, 'utf8'));
} catch (invalid) {
  console.error(`Reporte de auditoria npm ilegible (${reportPath}): ${invalid.message}`);
  process.exit(1);
}
if (report.error) {
  console.error(`npm audit devolvio un error: ${report.error.summary ?? report.error.code ?? 'desconocido'}`);
  process.exit(1);
}
if (report.auditReportVersion !== 2 || !report.metadata
    || typeof report.vulnerabilities !== 'object' || report.vulnerabilities === null) {
  console.error('Reporte npm audit invalido: se esperaba auditReportVersion 2 con metadata y vulnerabilities.');
  process.exit(1);
}
const vulnerabilities = report.vulnerabilities;
const blocking = [];
const majorOnly = [];
const unfixed = [];

for (const [pkg, info] of Object.entries(vulnerabilities)) {
  const fix = info.fixAvailable;
  const entry = {
    package: pkg,
    severity: info.severity ?? 'unknown',
    isDirect: Boolean(info.isDirect),
    range: info.range ?? null,
    fixAvailable: fix ?? false,
    advisories: (info.via ?? [])
      .filter(item => typeof item === 'object')
      .map(item => ({
        source: item.source ?? null,
        name: item.name ?? null,
        title: item.title ?? null,
        severity: item.severity ?? null,
        url: item.url ?? null,
        range: item.range ?? null,
      })),
  };
  const fixableNow = fix === true || (fix && typeof fix === 'object' && fix.isSemVerMajor === false);
  if (fixableNow) {
    entry.status = 'fixable-now';
    blocking.push(entry);
  } else if (fix && typeof fix === 'object' && fix.isSemVerMajor === true) {
    entry.status = 'major-upgrade-required';
    majorOnly.push(entry);
  } else {
    entry.status = 'no-fix';
    unfixed.push(entry);
  }
}

const policy = {
  generatedAt: new Date().toISOString(),
  source: reportPath,
  policy: 'Fail only when a non-major fix is available; major-only and unfixed findings are reported as warnings.',
  totals: {
    reported: Object.keys(vulnerabilities).length,
    blocking: blocking.length,
    majorOnly: majorOnly.length,
    unfixed: unfixed.length,
    bySeverity: report.metadata?.vulnerabilities ?? {},
  },
  blocking,
  majorOnly,
  unfixed,
};

writeFileSync(policyPath, `${JSON.stringify(policy, null, 2)}\n`);

function fixLabel(item) {
  if (item.fixAvailable === true) {
    return 'disponible';
  }
  if (item.fixAvailable && typeof item.fixAvailable === 'object') {
    const suffix = item.fixAvailable.isSemVerMajor ? ' (version mayor)' : '';
    return `\`${item.fixAvailable.name}@${item.fixAvailable.version}\`${suffix}`;
  }
  return 'sin correccion';
}

const table = items => items.length
  ? [
      '| Paquete | Severidad | Directa | Rango | Correccion |',
      '| --- | --- | --- | --- | --- |',
      ...items.map(item => `| \`${item.package}\` | ${item.severity} | ${item.isDirect ? 'si' : 'no'} | \`${item.range ?? '-'}\` | ${fixLabel(item)} |`),
    ].join('\n')
  : '_Sin hallazgos._';

const summary = [
  '## Auditoria de dependencias npm (produccion)',
  '',
  `- Total reportado: **${policy.totals.reported}**`,
  `- Corregibles ahora (bloqueantes): **${blocking.length}**`,
  `- Requieren salto de version mayor (advertencia): **${majorOnly.length}**`,
  `- Sin correccion disponible (advertencia): **${unfixed.length}**`,
  '',
  '### Bloqueantes (corregibles sin cambio mayor)',
  '',
  table(blocking),
  '',
  '### Advertencias: requieren version mayor (no bloqueante)',
  '',
  table(majorOnly),
  '',
  '### Advertencias: sin correccion (no bloqueante)',
  '',
  table(unfixed),
  '',
].join('\n');

if (process.env.GITHUB_STEP_SUMMARY) {
  appendFileSync(process.env.GITHUB_STEP_SUMMARY, `${summary}\n`);
}
console.log(summary);
console.log(`Reporte estructurado: ${policyPath}`);

if (blocking.length > 0) {
  console.error(`Fallo: ${blocking.length} vulnerabilidad(es) corregible(s) dentro del rango actual.`);
  process.exit(1);
}
console.log('OK: sin vulnerabilidades corregibles dentro del rango actual.');
