import type { Config } from "tailwindcss";

export default {
    darkMode: "class",
    content: ["./index.html", "./src/**/*.{js,ts,jsx,tsx}", "./src/subwindows/**/*.html"],
    theme: {
        extend: {
            fontSize: {
                xs: ["0.71875rem", { lineHeight: "1rem" }], // 11.5px (was 12px)
                sm: ["0.8125rem", { lineHeight: "1.125rem" }], // 13px (was 14px)
                base: ["0.875rem", { lineHeight: "1.25rem" }], // 14px (was 16px)
                lg: ["1rem", { lineHeight: "1.5rem" }], // 16px (was 18px)
                xl: ["1.125rem", { lineHeight: "1.625rem" }], // 18px (was 20px)
                "2xl": ["1.375rem", { lineHeight: "1.875rem" }], // 22px (was 24px)
                "3xl": ["1.75rem", { lineHeight: "2.125rem" }], // 28px (was 30px)
                "4xl": ["2rem", { lineHeight: "2.375rem" }], // 32px (was 36px)
            },
            fontFamily: {
                sans: [
                    "-apple-system",
                    "BlinkMacSystemFont",
                    "SF Pro Text",
                    "SF Pro Display",
                    "Segoe UI",
                    "Roboto",
                    "Helvetica Neue",
                    "Arial",
                    "sans-serif",
                ],
                mono: [
                    "SF Mono",
                    "Monaco",
                    "Cascadia Code",
                    "Roboto Mono",
                    "Consolas",
                    "Liberation Mono",
                    "Courier New",
                    "monospace",
                ],
            },
            colors: {
                border: "hsl(var(--border))",
                input: "hsl(var(--input))",
                ring: "hsl(var(--ring))",
                background: "hsl(var(--background))",
                foreground: "hsl(var(--foreground))",
                primary: {
                    DEFAULT: "hsl(var(--primary))",
                    foreground: "hsl(var(--primary-foreground))",
                },
                secondary: {
                    DEFAULT: "hsl(var(--secondary))",
                    foreground: "hsl(var(--secondary-foreground))",
                },
                destructive: {
                    DEFAULT: "hsl(var(--destructive))",
                    foreground: "hsl(var(--destructive-foreground))",
                },
                muted: {
                    DEFAULT: "hsl(var(--muted))",
                    foreground: "hsl(var(--muted-foreground))",
                },
                accent: {
                    DEFAULT: "hsl(var(--accent))",
                    foreground: "hsl(var(--accent-foreground))",
                },
                popover: {
                    DEFAULT: "hsl(var(--popover))",
                    foreground: "hsl(var(--popover-foreground))",
                },
                card: {
                    DEFAULT: "hsl(var(--card))",
                    foreground: "hsl(var(--card-foreground))",
                },
            },
            borderRadius: {
                lg: "var(--radius)",
                md: "calc(var(--radius) - 2px)",
                sm: "calc(var(--radius) - 4px)",
            },
        },
    },
    plugins: [],
} satisfies Config;
