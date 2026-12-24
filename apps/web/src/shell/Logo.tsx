/** Same drawing as assets/logo.svg, with the colors of the theme (FTW-239). */
export const Logo = () => (
  <svg className="fp-logo" viewBox="0 0 512 512" aria-hidden="true">
    <rect className="fp-logo__tile" width="512" height="512" rx="114" />
    <g transform="matrix(1 0 -.2126 1 137 98)">
      <path className="fp-logo__lanes" d="M0 0h306l-22 88H0zM0 114h212l-22 88H0z" />
      <path className="fp-logo__dot" d="M0 228h88v88H0z" />
    </g>
  </svg>
);
