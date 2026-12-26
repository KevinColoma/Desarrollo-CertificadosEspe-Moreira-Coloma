#!/usr/bin/env node
/**
 * Archivo: check-pinned-refs.mjs. Modulo: CI.
 * Falla si un workflow usa una action sin SHA de 40 caracteres o una imagen Docker sin digest.
 */
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';

const WORKFLOW_DIR = '.github/workflows';
const SHA_REF = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+(?:\/[^@\s]+)?@[0-9a-f]{40}$/;
const DIGEST = /@sha256:[0-9a-f]{64}(\s|$|["'])/;
const ENV_IMAGE = /^\s*([A-Z][A-Z0-9_]*_IMAGE):\s*["']?([^"'\s#]+)["']?\s*(?:#.*)?$/;

const problems = [];
const workflowFiles = [];

function collect(dir) {
  for (const entry of readdirSync(dir)) {
    const path = join(dir, entry);
    if (statSync(path).isDirectory()) {
      collect(path);
    } else if (/\.ya?ml$/.test(entry)) {
      workflowFiles.push(path);
    }
  }
}

collect(WORKFLOW_DIR);

for (const file of workflowFiles) {
  const rel = relative('.', file).replaceAll('\\', '/');
  const lines = readFileSync(file, 'utf8').split(/\r?\n/);
  lines.forEach((line, index) => {
    const where = `${rel}:${index + 1}`;

    const uses = line.match(/^\s*(?:-\s*)?uses:\s*['"]?([^'"\s#]+)['"]?/);
    if (uses && !uses[1].startsWith('./')) {
      if (!SHA_REF.test(uses[1])) {
        problems.push(`${where}: action sin SHA de 40 hex -> ${uses[1]}`);
      }
    }

    const image = line.match(/^\s*image:\s*['"]?([^'"\s#]+)['"]?/);
    if (image) {
      if (!/@sha256:[0-9a-f]{64}$/.test(image[1])) {
        problems.push(`${where}: imagen de servicio sin digest -> ${image[1]}`);
      }
    }

    const envImage = line.match(ENV_IMAGE);
    if (envImage && envImage[2].includes('/') && !envImage[2].startsWith('${{')) {
      if (!/@sha256:[0-9a-f]{64}$/.test(envImage[2])) {
        problems.push(`${where}: ${envImage[1]} sin digest -> ${envImage[2]}`);
      }
    }

    if (/docker\s+run/.test(line) && !DIGEST.test(line) && !/"\$[A-Z][A-Z0-9_]*_IMAGE"/.test(line)) {
      problems.push(`${where}: docker run sin imagen fijada por digest o variable *_IMAGE verificada`);
    }
  });
}

if (!workflowFiles.length) {
  console.error(`No se encontraron workflows en ${WORKFLOW_DIR}.`);
  process.exit(1);
}

if (problems.length) {
  console.error('Referencias externas sin fijar:');
  for (const problem of problems) {
    console.error(` - ${problem}`);
  }
  process.exit(1);
}

console.log(`OK: ${workflowFiles.length} workflow(s) con actions por SHA e imágenes por digest.`);
