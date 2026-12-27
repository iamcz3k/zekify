import sharp from "sharp";
import { mkdir, readFile, writeFile, copyFile } from "node:fs/promises";

// v3.8.9 uses the exact navyicon.png served by the official Zekify website
// for the launcher, splash, in-app brand marks, favicon and touch icon.
const navyIcon = await readFile("assets/navyicon.png");
const navyMetadata = await sharp(navyIcon).metadata();
if (navyMetadata.format !== "png" || !navyMetadata.width || navyMetadata.width !== navyMetadata.height || navyMetadata.width < 256) {
  throw new Error("The official navyicon.png is invalid or is not a sufficiently large square PNG.");
}
await writeFile("assets/zekify-icon-v3.png", navyIcon);
await writeFile("assets/zekify-touch-v3.png", navyIcon);
await writeFile("assets/zekify-favicon.png", navyIcon);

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
