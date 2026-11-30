import js from '@eslint/js';
import globals from 'globals';

export default [
  { ignores: ['android/', 'ios/', 'node_modules/', '.github/license-tool/'] },
  js.configs.recommended,
  {
    files: ['**/*.{js,mjs}'],
    languageOptions: {
      ecmaVersion: 2024,
      sourceType: 'module',
      globals: globals.node,
    },
  },
];
