// Three trucks on real streets of the city behind the card (FTW-301). The graphics card moves them,
// so the page stays fluid on a phone. The numbers are the 1300 x 1700 units of the picture.
document.addEventListener("DOMContentLoaded", () => {
  const LAP_MILLIS = 38_000;
  const STEPS = 90;
  const highway =
    "M2 995L155 869Q175 852 180 853Q185 853 194 829Q204 800 206 786Q208 771 208 746Q207 721 211 700Q215 679 226 662Q236 646 244 638Q252 629 275 617Q307 599 326 592Q346 584 370 579Q394 575 432 570Q458 567 469 560Q480 554 486 547Q492 540 505 516Q517 492 541 472Q560 455 571 437Q582 419 588 388Q600 365 609 356Q617 348 654 332Q678 322 694 320Q711 318 825 338Q851 342 859 338Q867 333 880 319Q882 321 939 218Q952 195 970 129Q972 115 968 58";
  const avenue =
    "M137 1355L107 1325Q89 1307 146 1259L226 1215Q248 1202 325 1174Q350 1165 370 1149L908 722Q929 706 952 675L1302 391";
  const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const city = document.createElement("div");
  city.id = "fp-trucks";
  city.setAttribute("aria-hidden", "true");

  /** The places of one street, each with the direction of the truck. */
  function stepsOf(street) {
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", street);
    const length = path.getTotalLength();
    let turn = 0;
    return Array.from({ length: STEPS + 1 }, (_, step) => {
      const at = (length * step) / STEPS;
      const [from, here, to] = [at - 6, at, at + 6].map((place) => path.getPointAtLength(place));
      const angle = (Math.atan2(to.y - from.y, to.x - from.x) * 180) / Math.PI;
      // The short way round, never a full turn.
      turn += ((((angle - turn) % 360) + 540) % 360) - 180;
      return { transform: `translate(calc(${here.x} * var(--unit)), calc(${here.y} * var(--unit))) rotate(${turn}deg)` };
    });
  }

  for (const [street, start] of [[highway, 0.21], [highway, 0.71], [avenue, 0.24]]) {
    const truck = document.createElement("i");
    city.append(truck);
    const drive = truck.animate(stepsOf(street), { duration: LAP_MILLIS, iterations: Infinity });
    drive.currentTime = start * LAP_MILLIS;
    if (still) drive.pause();
  }
  document.body.prepend(city);
});
