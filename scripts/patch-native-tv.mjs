import { readFile, writeFile, mkdir } from "node:fs/promises";

const gradlePath = "android/app/build.gradle";
let gradle = await readFile(gradlePath, "utf8");
if (!gradle.includes('flavorDimensions "device"')) {
  const anchor = /android\s*\{/;
  if (!anchor.test(gradle)) throw new Error("Android Gradle block not found");
  gradle = gradle.replace(anchor, match => match + `
    flavorDimensions "device"
    productFlavors {
        mobile {
            dimension "device"
        }
        tv {
            dimension "device"
            applicationIdSuffix ".tv"
            versionNameSuffix "-tv"
        }
        firetv {
            dimension "device"
            applicationIdSuffix ".firetv"
            versionNameSuffix "-firetv"
        }
    }
`);
}
await writeFile(gradlePath, gradle);

const overlay = (label) => `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" xmlns:tools="http://schemas.android.com/tools">
    <uses-feature android:name="android.software.leanback" android:required="true" />
    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />
    <application android:label="Zekify ${label}" tools:replace="android:label">
        <activity
            android:name="com.v3x.zekify.MainActivity"
            android:screenOrientation="landscape"
            android:resizeableActivity="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
`;

for (const [flavor, label] of [["tv", "TV"], ["firetv", "Fire TV"]]) {
  const dir = `android/app/src/${flavor}`;
  await mkdir(dir, { recursive: true });
  await writeFile(`${dir}/AndroidManifest.xml`, overlay(label));
}
console.log("Created independent mobile, Android TV and Fire TV product flavors.");
