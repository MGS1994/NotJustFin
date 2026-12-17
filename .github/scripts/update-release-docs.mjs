#!/usr/bin/env node
/**
 * NotJustFin Automated Release, Changelog & README Synchronizer
 *
 * Computes the next semantic version from package.json + git tags,
 * generates structured release notes from commits since the last tag,
 * updates README.md, CHANGELOG.md, and version metadata, and writes
 * outputs to GITHUB_OUTPUT for the GitHub Actions release pipeline.
 */

import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

const isDryRun = process.argv.includes('--dry-run');
const rootDir = process.cwd();
const repoSlug = process.env.GITHUB_REPOSITORY || 'MGS1994/NotJustFin';
const bumpType = (process.env.BUMP_TYPE || 'auto').trim().toLowerCase();

function runGit(args) {
  try {
    return execFileSync('git', args, {
      cwd: rootDir,
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'pipe'],
    }).trim();
  } catch {
    return '';
  }
}

function parseSemver(raw) {
  const cleaned = String(raw || '').trim().replace(/^v/i, '');
  const match = cleaned.match(/^(\d+)\.(\d+)\.(\d+)/);
  if (!match) return [0, 3, 0];
  return [Number(match[1]), Number(match[2]), Number(match[3])];
}

function compareSemver(a, b) {
  for (let i = 0; i < 3; i++) {
    if (a[i] !== b[i]) return a[i] - b[i];
  }
  return 0;
}

function formatSemver(parts) {
  return `${parts[0]}.${parts[1]}.${parts[2]}`;
}

function findLatestTag() {
  const raw = runGit(['tag', '--list', 'v[0-9]*.[0-9]*.[0-9]*']);
  if (!raw) return null;
  const tags = raw
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((tag) => /^v\d+\.\d+\.\d+$/.test(tag));
  if (tags.length === 0) return null;
  tags.sort((t1, t2) => compareSemver(parseSemver(t2), parseSemver(t1)));
  return tags[0];
}

function resolveNextVersion(baseVersion, latestTag, mode) {
  const base = parseSemver(baseVersion);
  const latest = latestTag ? parseSemver(latestTag) : null;
  const anchor = latest && compareSemver(latest, base) >= 0 ? latest : base;

  if (mode === 'major') return [anchor[0] + 1, 0, 0];
  if (mode === 'minor') return [anchor[0], anchor[1] + 1, 0];
  if (mode === 'patch') return [anchor[0], anchor[1], anchor[2] + 1];

  // Auto mode: if base version in repo is newer than latest tag (or no tags exist), release base directly;
  // otherwise auto-increment minor from latest tag (0.3.0 -> 0.4.0 -> 0.5.0).
  if (!latest || compareSemver(base, latest) > 0) {
    return base;
  }
  return [latest[0], latest[1] + 1, 0];
}

function collectCommits(previousTag) {
  const range = previousTag ? `${previousTag}..HEAD` : 'HEAD';
  const log = runGit([
    'log',
    range,
    '--no-merges',
    '--pretty=format:%h%x09%s',
    '-n',
    '30',
  ]);
  if (!log) return [];

  return log
    .split(/\r?\n/)
    .map((line) => {
      const [hash, ...rest] = line.split('\t');
      const subject = rest.join('\t').trim();
      return { hash: (hash || '').trim(), subject };
    })
    .filter(
      (entry) =>
        entry.subject.length > 0 &&
        !entry.subject.includes('[skip ci]') &&
        !entry.subject.startsWith('docs(release):')
    );
}

function replaceMarkerBlock(content, markerName, replacementBody) {
  const startMarker = `<!-- ${markerName}_START -->`;
  const endMarker = `<!-- ${markerName}_END -->`;
  const startIdx = content.indexOf(startMarker);
  const endIdx = content.indexOf(endMarker);
  if (startIdx === -1 || endIdx === -1 || endIdx < startIdx) {
    return content;
  }
  const before = content.slice(0, startIdx + startMarker.length);
  const after = content.slice(endIdx);
  return `${before}\n${replacementBody}\n${after}`;
}

// 1. Resolve version & Android versionCode
const pkgPath = path.join(rootDir, 'package.json');
const pkgJson = JSON.parse(fs.readFileSync(pkgPath, 'utf8'));
const baseVersion = pkgJson.version || '0.3.0';
const latestTag = findLatestTag();
const nextParts = resolveNextVersion(baseVersion, latestTag, bumpType);
const nextVersion = formatSemver(nextParts);
const tagName = `v${nextVersion}`;
const versionCode = nextParts[0] * 10000 + nextParts[1] * 100 + nextParts[2];
const apkName = `NotJustFin-${tagName}.apk`;
const releaseDate = new Date().toISOString().slice(0, 10);

// 2. Gather commits & build release notes
const commits = collectCommits(latestTag);
const bulletLines =
  commits.length > 0
    ? commits.map((c) => `- ${c.subject} (\`${c.hash}\`)`)
    : [`- Automated NotJustFin ${tagName} build with modern fluid UI and all-codec FFmpeg playback.`];

const latestHighlight =
  commits.length > 0
    ? commits[0].subject.replace(/\s+/g, ' ').slice(0, 120)
    : 'Modern fluid cinema UI & Media3 all-codec FFmpeg playback';

const repoDescription = `NotJustFin ${tagName} — Modern Jellyfin & Nova-style SMB2/SMB3 cinema client for Android, Android TV & Google TV`;

const releaseNotesLines = [
  `## NotJustFin ${tagName}`,
  '',
  `A modern, fluid **Jellyfin** & **Nova-style SMB2/SMB3** cinema streaming client for **Android, Android TV & Google TV** featuring hardware + FFmpeg all-codec playback (AC3, E-AC3, Atmos, DTS, TrueHD, FLAC, Opus, HEVC, Dolby Vision, VP9, AV1), 10-foot TV UI with D-pad navigation & Google TV Play Next sync, automatic zero-key poster/metadata scraping + local NFO fallback, auto-loaded SMB subtitles, and persistent encrypted credentials.`,
  '',
  `### What's Changed`,
  ...bulletLines,
  '',
  `### Universal Android & Android TV / Google TV APK`,
  `- Download **\`${apkName}\`** from the **Assets** section below (works on Android phones, tablets, Android TV, and Google TV).`,
  `- Install directly or update right inside NotJustFin via **Check for Updates** (your saved Jellyfin login, SMB shares, and watch progress stay intact).`,
];

if (latestTag) {
  releaseNotesLines.push(
    '',
    `**Full Changelog**: https://github.com/${repoSlug}/compare/${latestTag}...${tagName}`
  );
}

const releaseNotesMarkdown = `${releaseNotesLines.join('\n')}\n`;

// 3. Prepare updated README.md
const readmePath = path.join(rootDir, 'README.md');
let updatedReadme = fs.readFileSync(readmePath, 'utf8');

updatedReadme = replaceMarkerBlock(
  updatedReadme,
  'AUTO_VERSION',
  `# NotJustFin (${tagName})`
);

updatedReadme = replaceMarkerBlock(
  updatedReadme,
  'AUTO_DESCRIPTION',
  `A modern, fluid **Jellyfin** & **Nova-style SMB** cinema streaming client (**${tagName}**) built natively for **Android, Android TV & Google TV** (Kotlin, Jetpack Compose, Media3 ExoPlayer + Jellyfin FFmpeg all-codec decoder + SMB2/SMB3).`
);

updatedReadme = replaceMarkerBlock(
  updatedReadme,
  'AUTO_DOWNLOAD',
  `- **Latest Universal APK (${tagName})**: [Download ${apkName}](https://github.com/${repoSlug}/releases/download/${tagName}/${apkName}) _(Android Phones, Tablets, Android TV & Google TV)_\n- **All Releases & History**: [View GitHub Releases](https://github.com/${repoSlug}/releases)`
);

const readmeNotesSnippet = [
  `### ${tagName} (${releaseDate})`,
  ...bulletLines.slice(0, 8),
  '',
  `_Latest update: ${latestHighlight}. See [CHANGELOG.md](CHANGELOG.md) for full release history._`,
].join('\n');

updatedReadme = replaceMarkerBlock(
  updatedReadme,
  'AUTO_RELEASE_NOTES',
  readmeNotesSnippet
);

// 4. Prepare updated CHANGELOG.md
const changelogPath = path.join(rootDir, 'CHANGELOG.md');
const existingChangelog = fs.existsSync(changelogPath)
  ? fs.readFileSync(changelogPath, 'utf8')
  : '# Changelog\n\nAll notable updates to **NotJustFin** are documented automatically on every release.\n';

const newChangelogEntry = [
  `## ${tagName} (${releaseDate})`,
  '',
  ...bulletLines,
  '',
].join('\n');

let updatedChangelog = existingChangelog;
if (!existingChangelog.includes(`## ${tagName} (`)) {
  const firstReleaseIdx = existingChangelog.indexOf('\n## ');
  if (firstReleaseIdx !== -1) {
    updatedChangelog =
      existingChangelog.slice(0, firstReleaseIdx + 1) +
      newChangelogEntry +
      '\n' +
      existingChangelog.slice(firstReleaseIdx + 1);
  } else {
    updatedChangelog = `${existingChangelog.trimEnd()}\n\n${newChangelogEntry}`;
  }
}

// 5. Write files (unless --dry-run)
if (!isDryRun) {
  fs.writeFileSync(path.join(rootDir, 'release-notes.md'), releaseNotesMarkdown, 'utf8');
  fs.writeFileSync(readmePath, updatedReadme, 'utf8');
  fs.writeFileSync(changelogPath, updatedChangelog, 'utf8');

  // Keep package.json version synced to the released version
  if (pkgJson.version !== nextVersion) {
    pkgJson.version = nextVersion;
    fs.writeFileSync(pkgPath, `${JSON.stringify(pkgJson, null, 2)}\n`, 'utf8');
  }
}

// 6. Export outputs for GitHub Actions
const githubOutput = process.env.GITHUB_OUTPUT;
if (githubOutput && !isDryRun) {
  const outputs = [
    `version=${nextVersion}`,
    `tag=${tagName}`,
    `version_code=${versionCode}`,
    `apk_name=${apkName}`,
    `repo_description=${repoDescription}`,
  ];
  fs.appendFileSync(githubOutput, `${outputs.join('\n')}\n`, 'utf8');
}

console.log(
  JSON.stringify(
    {
      dryRun: isDryRun,
      previousTag: latestTag,
      nextVersion,
      tagName,
      versionCode,
      apkName,
      repoDescription,
      commitsIncluded: commits.length,
    },
    null,
    2
  )
);
