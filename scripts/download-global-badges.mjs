import fs from "node:fs/promises";
import path from "node:path";
import sharp from "sharp";

const REPOSITORY = "JoseArroyave/football-logos";
const TREE_URL = "https://api.github.com/repos/" + REPOSITORY + "/git/trees/main?recursive=1";
const RAW_BASE = "https://raw.githubusercontent.com/" + REPOSITORY + "/refs/heads/main/";
const ROOT = path.resolve("native-android/assets/football/badges");
const PAGE_CONCURRENCY = Number(process.env.BADGE_IMAGE_CONCURRENCY || 8);
const MIN_BADGES = Number(process.env.MIN_BADGES || 300);
const MAX_BADGES = Number(process.env.MAX_BADGES || 0);
const OFFLINE_COUNTRIES = new Set([
  "england", "spain", "germany", "italy", "france", "portugal",
  "netherlands", "scotland", "turkey", "saudi-arabia", "brazil",
  "argentina", "usa", "united-states", "mexico", "japan",
  "south-korea", "egypt", "morocco", "south-africa", "nigeria",
  "ghana", "senegal", "ivory-coast", "algeria", "belgium",
  "croatia", "australia", "india"
]);

function normalize(value) {
  return String(value || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .toLowerCase().replace(/[^a-z0-9]+/g, "");
}
function safeName(value) {
  return String(value || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") || "team";
}
async function request(url, binary = false, attempt = 0) {
  const headers = {
    "User-Agent": "Zekify/3.8.1 (free football app; MIT-licensed logo source attribution included)",
    "Accept": binary ? "image/svg+xml,image/*;q=0.9,*/*;q=0.5" : "application/vnd.github+json,application/json"
  };
  if (url.startsWith("https://api.github.com/") && process.env.GITHUB_TOKEN) headers.Authorization = "Bearer " + process.env.GITHUB_TOKEN;
  const response = await fetch(url, {
    headers,
    signal: AbortSignal.timeout(binary ? 25000 : 30000)
  });
  if ((response.status === 429 || response.status >= 500) && attempt < 4) {
    const wait = Math.min(8000, 700 * (attempt + 1));
    await new Promise(resolve => setTimeout(resolve, wait));
    return request(url, binary, attempt + 1);
  }
  if (!response.ok) throw new Error("HTTP " + response.status + " for " + url);
  return binary ? Buffer.from(await response.arrayBuffer()) : response.json();
}
async function mapLimit(items, limit, task) {
  const results = new Array(items.length);
  let cursor = 0;
  const workers = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (true) {
      const index = cursor++;
      if (index >= items.length) return;
      try { results[index] = await task(items[index], index); }
      catch (error) { results[index] = { error: error.message }; }
    }
  });
  await Promise.all(workers);
  return results;
}
function runSelfTest() {
  const tests = [
    [normalize("Bayern München"), "bayernmunchen"],
    [normalize("Real Madrid CF"), "realmadridcf"],
    [safeName("Paris Saint-Germain"), "paris-saint-germain"],
    [OFFLINE_COUNTRIES.has("germany"), true],
    [OFFLINE_COUNTRIES.has("spain"), true]
  ];
  for (const [actual, expected] of tests) {
    if (actual !== expected) throw new Error("Badge pack self-test failed: " + actual + " !== " + expected);
  }
  console.log("Compact MIT football badge pack self-test passed.");
}
if (process.argv.includes("--self-test")) {
  runSelfTest();
} else {
  const tree = await request(TREE_URL);
  if (!Array.isArray(tree.tree) || tree.truncated) throw new Error("GitHub logo repository tree was missing or truncated.");
  const files = tree.tree.filter(entry => entry.type === "blob"
    && entry.path.startsWith("logos/")
    && entry.path.toLowerCase().endsWith(".svg")
    && entry.path.split("/").length === 3);
  const selected = files.filter(entry => OFFLINE_COUNTRIES.has(entry.path.split("/")[1].toLowerCase()));
  const unique = new Map();
  for (const entry of selected) {
    const parts = entry.path.split("/");
    const country = parts[1].toLowerCase();
    const fileName = parts[parts.length - 1];
    const name = fileName.toLowerCase().endsWith(".svg") ? fileName.slice(0, -4).replace(/[_-]+/g, " ").trim() : fileName;
    const key = country + "::" + normalize(name);
    if (name && !unique.has(key)) unique.set(key, { country, name, fileName, sourcePath: entry.path });
  }
  let records = [...unique.values()];
  if (MAX_BADGES > 0) records = records.slice(0, MAX_BADGES);
  if (records.length < MIN_BADGES) {
    throw new Error("Compact badge pack found only " + records.length + " teams; expected at least " + MIN_BADGES + ". Check selected country folder names.");
  }
  console.log("Found " + records.length + " club logos across " + OFFLINE_COUNTRIES.size + " selected countries in " + REPOSITORY + ".");
  await fs.rm(ROOT, { recursive: true, force: true });
  await fs.mkdir(path.join(ROOT, "teams"), { recursive: true });
  const index = {
    version: 2,
    source: REPOSITORY,
    repository_license: "MIT",
    artwork_source: "football-logos.cc",
    artwork_usage: "non-commercial editorial and fan use only; club marks remain trademarks of their owners",
    counts: { bundled_team_badges: 0, bundled_competition_badges: 0 },
    teams: {},
    competitions: {}
  };
  const downloaded = await mapLimit(records, PAGE_CONCURRENCY, async record => {
    const svg = await request(RAW_BASE + record.sourcePath, true);
    const relative = "football/badges/teams/" + record.country + "/" + safeName(record.name) + ".webp";
    const destination = path.join(ROOT, "teams", record.country, safeName(record.name) + ".webp");
    await fs.mkdir(path.dirname(destination), { recursive: true });
    const webp = await sharp(svg, { density: 144 })
      .resize(96, 96, { fit: "contain", background: { r: 0, g: 0, b: 0, alpha: 0 } })
      .webp({ quality: 78, effort: 5 })
      .toBuffer();
    await fs.writeFile(destination, webp);
    return { record, relative };
  });
  let failed = 0;
  let successCount = 0;
  for (const result of downloaded) {
    if (!result || result.error) { failed++; continue; }
    successCount++;
    const record = result.record;
    const key = normalize(record.name);
    const countryKey = normalize(record.country) + "::" + key;
    index.teams[countryKey] = result.relative;
    if (!index.teams[key]) index.teams[key] = result.relative;
  }
  const aliases = {
    "real madrid": { keys: ["real madrid", "real madrid cf", "real madrid club de futbol"], names: ["real madrid cf", "real madrid club de futbol"] },
    "barcelona": { keys: ["barcelona", "fc barcelona", "barcelona fc"], names: ["fc barcelona", "barcelona fc"] },
    "bayern munich": { keys: ["bayern munich", "bayern munchen", "fc bayern munchen", "fc bayern munich"], names: ["bayern munchen", "fc bayern munchen", "fc bayern munich"] },
    "paris saint germain": { keys: ["paris saint germain", "psg", "paris saint-germain"], names: ["psg", "paris saint-germain"] },
    "inter milan": { keys: ["inter milan", "internazionale", "fc internazionale milano"], names: ["internazionale", "fc internazionale milano"] },
    "atletico madrid": { keys: ["atletico madrid", "atletico de madrid", "atletico madrid cf"], names: ["atletico de madrid", "atletico madrid cf"] }
  };
  for (const [canonical, aliasSet] of Object.entries(aliases)) {
    const target = aliasSet.keys.map(name => index.teams[normalize(name)]).find(Boolean);
    if (!target) continue;
    index.teams[normalize(canonical)] = target;
    for (const alias of aliasSet.names) if (!index.teams[normalize(alias)]) index.teams[normalize(alias)] = target;
  }
  if (successCount < MIN_BADGES) throw new Error("Only " + successCount + " SVG badges converted successfully; expected at least " + MIN_BADGES + ".");
  index.counts.bundled_team_badges = successCount;
  await fs.writeFile(path.join(ROOT, "index.json"), JSON.stringify(index));
  const license = await request(RAW_BASE + "LICENSE", true);
  await fs.writeFile(path.join(ROOT, "FOOTBALL_LOGOS_LICENSE.txt"), license);
  await fs.writeFile(path.join(ROOT, "FOOTBALL_LOGOS_ATTRIBUTION.txt"), [
    "Football team badge assets are derived from " + REPOSITORY + ".",
    "Source repository: https://github.com/" + REPOSITORY,
    "Repository code license: MIT. The complete repository MIT license is included as FOOTBALL_LOGOS_LICENSE.txt.",
    "The SVG artwork is sourced from football-logos.cc and is not relicensed by the repository MIT license.",
    "Artwork terms: non-commercial editorial and fan use only. See https://football-logos.cc/license/.",
    "Club and competition names, emblems and marks remain the property of their respective rights holders.",
    "No affiliation with or endorsement by any club, league, federation or rights holder is implied."
  ].join("\n"));
  console.log("Bundled " + records.length + " compact offline team logos; " + failed + " failed downloads.");
  console.log("Indexed " + Object.keys(index.teams).length + " exact team names and aliases; competitions use genuine provider-logo fallback.");
}
