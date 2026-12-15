/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        atlas: {
          bg: 'rgb(var(--atlas-bg) / <alpha-value>)',
          surface: 'rgb(var(--atlas-surface) / <alpha-value>)',
          panel: 'rgb(var(--atlas-panel) / <alpha-value>)',
          elevated: 'rgb(var(--atlas-elevated) / <alpha-value>)',
          border: 'rgb(var(--atlas-border) / <alpha-value>)',
          'border-subtle': 'var(--atlas-border-subtle)',
          text: 'rgb(var(--atlas-text) / <alpha-value>)',
          muted: 'rgb(var(--atlas-muted) / <alpha-value>)',
          dim: 'rgb(var(--atlas-dim) / <alpha-value>)',
          cyan: '#22D3EE',
          'cyan-soft': '#67E8F9',
          blue: '#3B82F6',
          'blue-soft': '#60A5FA',
          violet: '#8B5CF6',
          'violet-soft': '#A78BFA',
        },
      },
      fontFamily: {
        display: ['Space Grotesk', 'Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        sans: ['Inter', 'ui-sans-serif', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['JetBrains Mono', 'ui-monospace', 'SFMono-Regular', 'Menlo', 'monospace'],
      },
      boxShadow: {
        panel: 'var(--atlas-shadow-panel)',
        glass: 'var(--atlas-shadow-glass)',
        'glow-cyan': '0 0 28px -6px rgba(34, 211, 238, 0.42)',
        'glow-violet': '0 0 28px -6px rgba(139, 92, 246, 0.42)',
        subtle: '0 1px 3px 0 rgba(2, 6, 23, 0.18)',
      },
      animation: {
        'pulse-slow': 'pulse 5s cubic-bezier(0.4, 0, 0.6, 1) infinite',
        shimmer: 'atlas-shimmer 2.2s linear infinite',
      },
      keyframes: {
        'atlas-shimmer': {
          '0%': { backgroundPosition: '-200% 0' },
          '100%': { backgroundPosition: '200% 0' },
        },
      },
    },
  },
  plugins: [],
};
