// Copies the version from the root package.json into every Gradle build file in the repo.
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const { version } = require(path.join(root, 'package.json'));

const BUILD_FILES = ['build.gradle', 'build.gradle.kts'];
const SKIP_DIRS = ['node_modules', 'build', 'bin'];
// Only an unindented `version = '...'` line: the project version, not one inside a block.
const VERSION_LINE = /^(version\s*=?\s*)(['"])[^'"\r\n]*\2/m;

function findBuildFiles(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      const skip = entry.name.startsWith('.') || SKIP_DIRS.includes(entry.name);
      return skip ? [] : findBuildFiles(fullPath);
    }
    return BUILD_FILES.includes(entry.name) ? [fullPath] : [];
  });
}

if (!version) {
  console.error('No "version" field in package.json');
  process.exit(1);
}

for (const file of findBuildFiles(root)) {
  const name = path.relative(root, file);
  const content = fs.readFileSync(file, 'utf8');

  if (!VERSION_LINE.test(content)) {
    console.error(`${name}: no version line found`);
    process.exitCode = 1;
    continue;
  }

  const updated = content.replace(VERSION_LINE, (_, prefix, quote) => `${prefix}${quote}${version}${quote}`);
  if (updated === content) {
    console.log(`${name}: already at ${version}`);
  } else {
    fs.writeFileSync(file, updated);
    console.log(`${name}: updated to ${version}`);
  }
}
