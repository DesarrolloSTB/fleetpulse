/** The square letters after the F, on the three lanes of the logo and with its slant. */
const LETTERS =
  "M322 0h96v316h-96zM322 228h260v88h-260zM600 0h260v88h-260zM600 114h260v88h-260zM600 228h260v88h-260zM878 0h260v88h-260zM878 114h260v88h-260zM878 228h260v88h-260zM1156 0h270v88h-270zM1243 0h96v316h-96zM1444 0h96v316h-96zM1444 0h260v88h-260zM1608 0h96v202h-96zM1444 114h260v88h-260zM1722 0h96v316h-96zM1886 0h96v316h-96zM1722 228h260v88h-260zM2000 0h96v316h-96zM2000 228h260v88h-260zM2278 0h260v88h-260zM2278 0h96v202h-96zM2278 114h260v88h-260zM2442 114h96v202h-96zM2278 228h260v88h-260zM2556 0h260v88h-260zM2556 114h260v88h-260zM2556 228h260v88h-260z";

/** The F of the logo: one path for each lane, because they move one by one (FTW-301). */
export const LogoLanes = () => (
  <>
    <path className="fp-wordmark__lanes" d="M0 0h306l-22 88H0z" />
    <path className="fp-wordmark__lanes" d="M0 114h212l-22 88H0z" />
    <path className="fp-wordmark__dot" d="M0 228h88v88H0z" />
  </>
);

/** The name of the product: its F is the one of the logo (FTW-244). The colors come from brand.css. */
export const Wordmark = () => (
  <svg className="fp-wordmark" viewBox="0 0 2883 316" role="img" aria-label="FleetPulse">
    <g transform="matrix(1 0 -.2126 1 67 0)">
      <LogoLanes />
      <path d={LETTERS} />
    </g>
  </svg>
);
