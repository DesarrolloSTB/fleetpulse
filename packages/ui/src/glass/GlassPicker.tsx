import { liquidGlass } from "./liquidGlass";
import { GlassDrop, useGlassDrag } from "./useGlassDrag";

export interface GlassPickerProps<T extends string | number> {
  /** Name of the group for screen readers. */
  label: string;
  options: readonly { value: T; label: string }[];
  value: T;
  onChange: (value: T) => void;
}

/** One choice of a few: tap an option, or drag the drop of glass to it (FTW-243). */
export function GlassPicker<T extends string | number>({ label, options, value, onChange }: GlassPickerProps<T>) {
  function pick(index: number) {
    const option = options[index];
    if (option && option.value !== value) onChange(option.value);
  }
  const { className, ...track } = useGlassDrag({
    count: options.length,
    active: options.findIndex((option) => option.value === value),
    onDrop: pick,
  });
  return (
    <div role="group" aria-label={label} className={`fp-picker ${className}`} {...track}>
      {/* A layer of its own: glass inside glass only bends what is in the outer one. */}
      <span className="fp-picker__bar fp-glass" ref={liquidGlass} aria-hidden="true" />
      <GlassDrop />
      {options.map((option, index) => (
        <button key={option.value} type="button" aria-pressed={option.value === value} onClick={() => pick(index)}>
          {option.label}
        </button>
      ))}
    </div>
  );
}
