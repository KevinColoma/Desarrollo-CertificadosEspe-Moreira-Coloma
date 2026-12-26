#!/usr/bin/env node
/**
 * Archivo: trivy-vuln-policy.mjs. Modulo: CI.
 * Politica Trivy: falla solo ante vulnerabilidades corregibles (FixedVersion) no incluidas en la linea base;
 * las no corregibles y las aceptadas en la linea base se reportan como advertencias.
 */
import { appendFileSync, existsSync, readFileSync, writeFileSync } from 'node:fs';

const [reportPath = 'trivy-backend.json', policyPath = 'trivy-backend-policy.json', baselinePath = ''] = process.argv.slice(2);

if (!existsSync(reportPath)) {
  console.error(`No existe el reporte de Trivy: ${reportPath}`);
  process.exit(1);
}

const baselineEntries = new Set();
if (baselinePath && existsSync(baselinePath)) {
  const baseline = JSON.parse(readFileSync(baselinePath, 'utf8'));
  for (const entry of baseline.entries ?? []) {
    baselineEntries.add(`${entry.id}|${entry.package}`);
  }
}

let report;
try {
  report = JSON.parse(readFileSync(reportPath, 'utf8'));
} catch (invalid) {
  console.error(`Reporte de Trivy ilegible (${reportPath}): ${invalid.message}`);
  process.exit(1);
}
if (!Array.isArray(report.Results)) {
  console.error('Reporte de Trivy invalido: falta la lista Results.');
  process.exit(1);
}
const seen = new Set();
const blocking = [];
const baselined = [];
const unfixed = [];
let scanned = 0;

for (const result of report.Results ?? []) {
  for (const vuln of result.Vulnerabilities ?? []) {
    scanned += 1;
    const key = `${vuln.VulnerabilityID}|${vuln.PkgName}`;
    seen.add(key);
    const entry = {
      id: vuln.VulnerabilityID,
      package: vuln.PkgName,
      installedVersion: vuln.InstalledVersion ?? null,
      fixedVersion: vuln.FixedVersion ?? null,
      severity: vuln.Severity ?? 'UNKNOWN',
      title: vuln.Title ?? null,
      primaryUrl: vuln.PrimaryURL ?? null,
    };
    if (vuln.FixedVersion) {
      if (baselineEntries.has(key)) {
        entry.status = 'baselined';
        baselined.push(entry);
      } else {
        entry.status = 'fixable';
        blocking.push(entry);
      }
    } else {
      entry.status = 'no-fix';
      unfixed.push(entry);
    }
  }
}

if (scanned === 0) {
  console.error('Reporte de Trivy sin vulnerabilidades analizadas (Results/Vulnerabilities vacios); se considera fallo del escaneo.');
  process.exit(1);
}

const staleBaseline = [...baselineEntries].filter(key => !seen.has(key));
const severityRank = { CRITICAL: 0, HIGH: 1, MEDIUM: 2, LOW: 3, UNKNOWN: 4 };
const sortBySeverity = (a, b) => (severityRank[a.severity] ?? 9) - (severityRank[b.severity] ?? 9)
  || a.package.localeCompare(b.package) || a.id.localeCompare(b.id);

const policy = {
  generatedAt: new Date().toISOString(),
  source: reportPath,
  baseline: baselinePath || null,
  policy: 'Fail only on fixable vulnerabilities not listed in the repository baseline; no-fix and baselined findings are warnings.',
  totals: {
    scanned,
    blocking: blocking.length,
    baselined: baselined.length,
    unfixed: unfixed.length,
    staleBaselineEntries: staleBaseline.length,
    bySeverity: {
      blocking: countBySeverity(blocking),
      baselined: countBySeverity(baselined),
      unfixed: countBySeverity(unfixed),
    },
  },
  blocking: blocking.sort(sortBySeverity),
  baselined: baselined.sort(sortBySeverity),
  unfixed: unfixed.sort(sortBySeverity),
  staleBaseline,
};

function countBySeverity(items) {
  return items.reduce((acc, item) => {
    acc[item.severity] = (acc[item.severity] ?? 0) + 1;
    return acc;
  }, {});
}

writeFileSync(policyPath, `${JSON.stringify(policy, null, 2)}\n`);

function rows(items, limit) {
  if (!items.length) {
    return '_Sin hallazgos._';
  }
  const shown = items.slice(0, limit);
  const lines = [
    '| Vulnerabilidad | Paquete | Instalada | Corregida en | Severidad |',
    '| --- | --- | --- | --- | --- |',
    ...shown.map(item => `| ${item.id} | \`${item.package}\` | \`${item.installedVersion ?? '-'}\` | \`${item.fixedVersion ?? '-'}\` | ${item.severity} |`),
  ];
  if (items.length > shown.length) {
    lines.push('', `_... y ${items.length - shown.length} hallazgo(s) mas en el artefacto JSON._`);
  }
  return lines.join('\n');
}

const summary = [
  '## Auditoria de dependencias del backend (Trivy SBOM)',
  '',
  `- Vulnerabilidades analizadas: **${scanned}**`,
  `- Corregibles nuevas (bloqueantes): **${blocking.length}**`,
  `- Corregibles en linea base aceptada (advertencia): **${baselined.length}**`,
  `- Sin correccion disponible (advertencia): **${unfixed.length}**`,
  `- Entradas de linea base ya no detectadas (revisar y depurar): **${staleBaseline.length}**`,
  '',
  '### Bloqueantes: corregibles fuera de la linea base',
  '',
  rows(blocking.sort(sortBySeverity), 40),
  '',
  '### Advertencias: sin correccion disponible',
  '',
  rows(unfixed.sort(sortBySeverity), 20),
  '',
  '### Linea base',
  '',
  baselinePath
    ? `Las ${baselined.length} vulnerabilidad(es) corregibles existentes estan aceptadas en \`${baselinePath}\` (dependencias heredadas de Spring Boot 3.3.4 pendientes de actualizacion institucional).`
    : 'No se definio linea base para este escaneo.',
  '',
].join('\n');

if (process.env.GITHUB_STEP_SUMMARY) {
  appendFileSync(process.env.GITHUB_STEP_SUMMARY, `${summary}\n`);
}
console.log(summary);
console.log(`Reporte estructurado: ${policyPath}`);

if (blocking.length > 0) {
  console.error(`Fallo: ${blocking.length} vulnerabilidad(es) corregible(s) fuera de la linea base.`);
  process.exit(1);
}
console.log('OK: sin vulnerabilidades corregibles fuera de la linea base.');
