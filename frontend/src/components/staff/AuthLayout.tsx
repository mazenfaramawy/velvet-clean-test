/** Sign-in pages: the brand on velvet beside a quiet form. */
export function AuthLayout({ title, intro, children }: { title: string; intro: string; children: React.ReactNode }) {
  return (
    <main className="grid min-h-dvh md:grid-cols-[minmax(0,5fr)_minmax(0,6fr)]">
      <div className="relative hidden flex-col justify-between overflow-hidden bg-brand p-10 text-brand-text md:flex">
        <div className="pointer-events-none absolute inset-4 rounded-[22px] border border-gold/40" aria-hidden />
        <span className="font-display relative text-[36px] leading-none">Velvet</span>
        <p className="font-display relative max-w-sm text-[23px] font-normal leading-snug text-brand-gold">
          Every table, every guest, every night.
        </p>
      </div>
      <div className="flex items-center justify-center px-5 py-12">
        <div className="w-full max-w-sm">
          <span className="font-display text-[30px] leading-none text-velvet-ink md:hidden">Velvet</span>
          <h1 className="mt-6 text-[26px] font-semibold md:mt-0">{title}</h1>
          <p className="mt-2 text-muted">{intro}</p>
          <div className="mt-8">{children}</div>
        </div>
      </div>
    </main>
  );
}
