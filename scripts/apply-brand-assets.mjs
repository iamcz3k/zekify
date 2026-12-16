import { createHash } from "node:crypto";
import { mkdir, readFile, writeFile, copyFile } from "node:fs/promises";
import { dirname } from "node:path";

const decode = async (source, target, expectedSha) => {
  const encoded = (await readFile(source, "utf8")).trim();
  const bytes = Buffer.from(encoded, "base64");
  const header = Buffer.concat([Buffer.from(`blob ${bytes.length}`), Buffer.from([0])]);
  const sha = createHash("sha1").update(header).update(bytes).digest("hex");
  if (sha !== expectedSha) throw new Error(`Brand asset checksum mismatch for ${source}: ${sha}`);
  await mkdir(dirname(target), { recursive: true });
  await writeFile(target, bytes);
};

// Use the current v3 Zekify TV brand artwork. This is the same orange TV mark
// shown by the live website favicon, but the 512px source preserves sharp edges.
// The launcher icon is restored separately by the workflow and remains untouched.
await decode("assets/zekify-v3-brand.png.base64", "assets/zekify-icon-v3.png", "a1cb03894e4537afd460945c8a9caef2ff80ecfe");
await decode("assets/zekify-touch-v3.png.base64", "assets/zekify-touch-v3.png", "993dfb2b4a69015e324f70342bf203063615e724");
await decode("assets/zekify-favicon.png.base64", "assets/zekify-favicon.png", "be5116f7d957c52dc9940b135c5f59d1d08ccb57");

await mkdir("public", { recursive: true });
await copyFile("assets/zekify-icon-v3.png", "public/zekify-logo-v3.png");
await copyFile("assets/zekify-favicon.png", "public/favicon.png");
await copyFile("assets/zekify-touch-v3.png", "public/apple-touch-icon.png");

const splashDir = "android/app/src/main/res/drawable-nodpi";
await mkdir(splashDir, { recursive: true });
await copyFile("assets/zekify-icon-v3.png", splashDir + "/zekify_splash_logo.png");
await writeFile("android/app/src/main/res/drawable/zekify_splash_background.xml", `<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@android:color/black" />
    <item>
        <bitmap android:src="@drawable/zekify_splash_logo" android:gravity="center" android:antialias="true" android:filter="true" />
    </item>
</layer-list>
`);

const stylesPath = "android/app/src/main/res/values/styles.xml";
let styles = await readFile(stylesPath, "utf8");
let cursor = 0, launchStart = -1, launchEnd = -1;
while ((cursor = styles.indexOf("<style", cursor)) !== -1) {
  const openEnd = styles.indexOf(">", cursor);
  if (openEnd === -1) break;
  const opening = styles.slice(cursor, openEnd + 1);
  const close = styles.indexOf("</style>", openEnd);
  if (close === -1) break;
  if (opening.includes("name=") && opening.includes("Launch")) {
    launchStart = cursor;
    launchEnd = close + "</style>".length;
    break;
  }
  cursor = close + "</style>".length;
}
if (launchStart < 0) throw new Error("Could not find generated Android launch theme; refusing to leave the launcher icon as splash");
let block = styles.slice(launchStart, launchEnd);
const items = [
  ["android:windowSplashScreenAnimatedIcon", "@drawable/zekify_splash_logo"],
  ["android:windowSplashScreenBackground", "#000000"],
  ["android:windowSplashScreenIconBackgroundColor", "@android:color/transparent"],
  ["android:windowBackground", "@drawable/zekify_splash_background"]
];
for (const [name] of items) {
  const marker = `name="${name}"`;
  const at = block.indexOf(marker);
  if (at >= 0) {
    const start = block.lastIndexOf("<item", at);
    const end = block.indexOf("</item>", at);
    if (start >= 0 && end >= 0) block = block.slice(0, start) + block.slice(end + 7);
  }
}
const additions = items.map(([name, value]) => `    <item name="${name}">${value}</item>`).join("\n");
block = block.replace("</style>", additions + "\n</style>");
styles = styles.slice(0, launchStart) + block + styles.slice(launchEnd);
await writeFile(stylesPath, styles);
console.log("Applied current live-favicon-matched v3 Zekify TV brand artwork to splash and in-app logo. Original launcher icon remains separate.");
