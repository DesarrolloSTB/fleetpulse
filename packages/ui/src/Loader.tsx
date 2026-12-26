import { LogoLanes } from "./Wordmark";

/** The F of the logo while a list loads: its lanes fill and empty (FTW-301). Without movement in the menus around it. */
export const Loader = ({ label }: { label: string }) => (
  <div className="fp-loader" aria-busy="true">
    <svg className="fp-wordmark" viewBox="0 0 386 316" aria-hidden="true">
      <g transform="matrix(1 0 -.2126 1 67 0)">
        <LogoLanes />
      </g>
    </svg>
    <p role="status">{label}</p>
  </div>
);
