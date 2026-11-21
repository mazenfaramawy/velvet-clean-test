import { forwardRef } from "react";

type Variant = "primary" | "secondary" | "quiet" | "danger";
type Size = "md" | "lg" | "sm";

const variants: Record<Variant, string> = {
  primary: "bg-velvet text-on-accent hover:bg-velvet-deep disabled:bg-line disabled:text-muted",
  // a disabled control must look disabled, not just slightly grey
  secondary: "bg-paper text-ink border border-line-strong hover:border-ink disabled:border-line disabled:bg-linen disabled:text-muted disabled:hover:border-line",
  quiet: "bg-transparent text-ink hover:bg-ink/5 disabled:text-muted disabled:hover:bg-transparent",
  danger: "bg-paper text-danger border border-danger/40 hover:bg-danger hover:text-on-status disabled:opacity-50",
};
const sizes: Record<Size, string> = {
  sm: "min-h-9 px-3 text-sm",
  md: "min-h-12 px-4 text-[15px]",
  lg: "min-h-14 px-6 text-base",
};

export interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant;
  size?: Size;
  busy?: boolean;
}

/** Large by default: hosts tap these on a tablet, often one-handed. */
export const Button = forwardRef<HTMLButtonElement, ButtonProps>(function Button(
  { variant = "primary", size = "md", busy, className = "", children, disabled, ...rest },
  ref,
) {
  return (
    <button
      ref={ref}
      disabled={disabled || busy}
      aria-busy={busy || undefined}
      className={`inline-flex items-center justify-center gap-2 rounded-[var(--radius-control)] font-medium transition-colors disabled:cursor-not-allowed ${variants[variant]} ${sizes[size]} ${className}`}
      {...rest}
    >
      {busy ? <span className="size-4 animate-spin rounded-full border-2 border-current border-e-transparent" aria-hidden /> : null}
      {children}
    </button>
  );
});
