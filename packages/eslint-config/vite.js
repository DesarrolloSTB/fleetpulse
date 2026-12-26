import pluginReactHooks from "eslint-plugin-react-hooks";
import globals from "globals";
import { config as baseConfig } from "./base.js";

/**
 * A custom ESLint configuration for React + Vite apps.
 *
 * @type {import("eslint").Linter.Config[]}
 */
export const config = [
  ...baseConfig,
  {
    languageOptions: {
      globals: {
        ...globals.browser,
      },
    },
    // Constants that Vite writes in the code, not variables of the computer.
    rules: { "turbo/no-undeclared-env-vars": ["warn", { allowList: ["^BASE_URL$", "^MODE$", "^TAURI_ANDROID$"] }] },
  },
  pluginReactHooks.configs.flat.recommended,
];
