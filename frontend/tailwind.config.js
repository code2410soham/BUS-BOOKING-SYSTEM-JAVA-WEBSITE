/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        navy: {
          DEFAULT: '#0a2342',
          light: '#1a3454',
          dark: '#071830',
        },
        accent: {
          DEFAULT: '#1a6fbd',
          dark: '#1558a0',
          light: '#3d8fd4',
        },
        charcoal: '#1e293b',
        offwhite: '#f8f9fb',
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
      },
    },
  },
  plugins: [],
}
