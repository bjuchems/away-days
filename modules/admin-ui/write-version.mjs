import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const version = readFileSync(new URL('../../VERSION', import.meta.url), 'utf8').trim();
const script = fileURLToPath(new URL('../../bin/ops/version.py', import.meta.url));
const python = process.platform === 'win32' ? 'python' : 'python3';
const build = process.env.AWAY_DAYS_BUILD_VERSION || execFileSync(python, [script], { encoding: 'utf8' }).trim();
const destination = new URL('./dist/admin-ui/browser/version.json', import.meta.url);
writeFileSync(destination, JSON.stringify({ version, build }) + '\n');
