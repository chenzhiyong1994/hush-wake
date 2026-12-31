"use strict";

const previewButtons = [...document.querySelectorAll("[data-preview]")];
const soundButtons = [...document.querySelectorAll("button[data-sound]")];
const sounds = {
  rain: { name: "绵密夜雨", description: "像窗外一场绵长的雨。", wave: "79886652132323667988665213232366" },
  ocean: { name: "深夜海浪", description: "随着潮汐，把今天轻轻放下。", wave: "37646899845423142523685923378567" },
  forest: { name: "清晨林鸟", description: "在林间的第一声鸟鸣里，慢下来。", wave: "54332254579445642223459921255331" },
  fire: { name: "轻柔壁炉", description: "听木柴轻响，留一室暖意。", wave: "13797876767775676655344133334343" },
};

function drawWave(selector, profile) {
  const bars = [...profile].map((level, i) => `M${i * 3 + 1.5} ${10 - level}v${level * 2}`);
  document.querySelector(selector).setAttribute("d", bars.join(""));
}

drawWave(".sleep-art .sound-wave path", sounds.rain.wave);
drawWave("#ring-preview .sound-wave path", "11234213467634598754327542342111");

function showPreview(mode) {
  const ringing = mode === "ring";
  document.querySelector("#phone-time").textContent = { alarm: "06:30", sleep: "22:30", ring: "07:30" }[mode];
  document.querySelector(".phone-nav").hidden = ringing;
  document.querySelector(".route-chip").hidden = ringing;
  document.querySelector("#phone-alarm-nav").classList.toggle("active", mode === "alarm");
  document.querySelector("#phone-sleep-nav").classList.toggle("active", mode === "sleep");
  previewButtons.forEach((button) => {
    const selected = button.dataset.preview === mode;
    document.querySelector(`#${button.dataset.preview}-preview`).hidden = !selected;
    button.setAttribute("aria-pressed", String(selected));
  });
}

previewButtons.forEach((button) => {
  button.addEventListener("click", () => showPreview(button.dataset.preview));
});

soundButtons.forEach((button) => {
  button.addEventListener("click", () => {
    const key = button.dataset.sound;
    const sound = sounds[key];
    soundButtons.forEach((item) => item.setAttribute("aria-pressed", String(item === button)));
    document.querySelector("#sound-description").textContent = `${sound.name} · ${sound.description}`;
    document.querySelector("#preview-sound-name").textContent = sound.name;
    drawWave(".sleep-art .sound-wave path", sound.wave);
    document.querySelector(".sleep-art").dataset.sound = key;
    const thumbnail = document.querySelector(`[data-scene="${key}"]`);
    document.querySelector(".scene-grid .active").classList.remove("active");
    thumbnail.classList.add("active");
    document.querySelector(".sleep-art img").src = thumbnail.querySelector("img").src;
    showPreview("sleep");
  });
  button.disabled = false;
});

document.querySelector(".preview-controls").hidden = false;
