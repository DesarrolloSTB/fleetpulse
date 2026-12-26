import { useEffect } from "react";

const REPEAT_MILLIS = 1_600;

/** Two short tones that repeat while an SOS waits. They are made here, so there is no sound file to download. */
export function useSiren(on: boolean): void {
  useEffect(() => {
    if (!on) return;
    const audio = new AudioContext();
    const tone = (hertz: number, delay: number) => {
      const source = audio.createOscillator();
      const volume = audio.createGain();
      source.frequency.value = hertz;
      volume.gain.value = 0.15;
      source.connect(volume).connect(audio.destination);
      source.start(audio.currentTime + delay);
      source.stop(audio.currentTime + delay + 0.25);
    };
    const play = () => {
      // A browser blocks the sound before the first click: ask again, and do not save up tones.
      if (audio.state !== "running") return void audio.resume();
      tone(880, 0);
      tone(660, 0.3);
    };
    play();
    const timer = setInterval(play, REPEAT_MILLIS);
    return () => {
      clearInterval(timer);
      void audio.close();
    };
  }, [on]);
}
