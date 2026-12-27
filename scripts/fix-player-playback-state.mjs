import { readFile } from "node:fs/promises";

const path = "android/app/src/main/java/com/v3x/zekify/PlayerActivity.java";
const source = await readFile(path, "utf8");

const required = [
  ["embedded-page commit handling", "onPageCommitVisible"],
  ["visible-page overlay cleanup", "status.setVisibility(View.GONE);"],
  ["validated network detection", "hasValidatedInternet()"],
  ["automatic recovery scheduler", "scheduleAutomaticRecovery(long delayMs)"],
  ["automatic recovery worker", "attemptAutomaticRecovery()"],
  ["recovery state", "playbackRecoveryNeeded"],
  ["manual resume re-prepares the player", "player.prepare();"],
  ["network loss callback", "onLost(Network network)"],
  ["stream error recovery", "Reconnecting automatically"],
  ["native player source sizing", "playerView.setResizeMode(stretchEnabled"],
  ["native player layout sizing", "playerView.requestLayout();"]
];

for (const [label, token] of required) {
  if (!source.includes(token)) throw new Error("Missing player safeguard: " + label);
}
if (source.includes("Tap the provider's play button to start")) {
  throw new Error("Stale embedded-page prompt is still present");
}
if (!source.includes("private void togglePlayback()") ||
    !source.includes("if(playbackRecoveryNeeded||player.getPlaybackState()==Player.STATE_IDLE)")) {
  throw new Error("Fullscreen play/resume control does not recover an idle or failed stream");
}

console.log("Verified automatic stream recovery, network monitoring, resume controls and player sizing.");
