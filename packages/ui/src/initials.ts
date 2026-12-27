/** Letters of the avatar: "Ana Pérez" -> "AP". */
export const initials = (name = "") =>
  name
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
