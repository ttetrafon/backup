// Copies the version from the root package.json into
// - Gradle build files
// - Java Constants files
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const { version } = require(path.join(root, 'package.json'));

const SKIP_DIRS = ['node_modules', 'build', 'bin'];
// Only an unindented `version = '...'` line: the project version, not one inside a block.
const GRADLE_VERSION_LINE = /^(version\s*=?\s*)(['"])[^'"\r\n]*\2/m;
const JAVA_VERSION_LINE = /(\bAPP_VERSION\s*=\s*)(")[^"\r\n]*"/;
const TARGETS = {
  'build.gradle': GRADLE_VERSION_LINE,
  'build.gradle.kts': GRADLE_VERSION_LINE,
  'Constants.java': JAVA_VERSION_LINE,
};

function findTargetFiles(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      const skip = entry.name.startsWith('.') || SKIP_DIRS.includes(entry.name);
      return skip ? [] : findTargetFiles(fullPath);
    }
    return Object.hasOwn(TARGETS, entry.name) ? [fullPath] : [];
  });
}

if (!version) {
  console.error('No "version" field in package.json');
  process.exit(1);
}

for (const file of findTargetFiles(root)) {
  const name = path.relative(root, file);
  const content = fs.readFileSync(file, 'utf8');
  const versionLine = TARGETS[path.basename(file)];

  if (!versionLine.test(content)) {
    console.error(`${name}: no version line found`);
    process.exitCode = 1;
    continue;
  }

  const updated = content.replace(versionLine, (_, prefix, quote) => `${prefix}${quote}${version}${quote}`);
  if (updated === content) {
    console.log(`${name}: already at ${version}`);
  } else {
    fs.writeFileSync(file, updated);
    console.log(`${name}: updated to ${version}`);
  }
}
