export default function WrappedLoading() {
  return (
    <div
      className="fixed inset-0 z-[110] flex items-center justify-center bg-[var(--strata-bg-canvas)]/95 p-0 backdrop-blur-xl sm:p-4"
      aria-busy="true"
      aria-live="polite"
    >
      <div className="relative flex h-dvh w-full max-w-[440px] flex-col overflow-hidden bg-[var(--strata-bg-surface)] p-4 sm:h-[min(90vh,820px)] sm:rounded-[32px] sm:border sm:border-[var(--strata-border-strong)]">
        {/* Progress segments */}
        <div className="flex items-center gap-1 pb-3">
          {Array.from({ length: 9 }).map((_, idx) => (
            <div
              key={idx}
              className="strata-skeleton h-1 flex-1 rounded-full bg-[var(--strata-bg-elevated)]"
            />
          ))}
        </div>

        {/* Floating header */}
        <div className="flex items-center justify-between gap-2 pb-4">
          <div className="strata-skeleton h-9 w-20 rounded-full bg-[var(--strata-bg-elevated)]" />
          <div className="flex items-center gap-1.5">
            <div className="strata-skeleton h-9 w-9 rounded-full bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-9 w-9 rounded-full bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-9 w-9 rounded-full bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-9 w-9 rounded-full bg-[var(--strata-bg-elevated)]" />
          </div>
        </div>

        {/* Center story content */}
        <div className="flex flex-1 flex-col justify-center space-y-5 px-1">
          <div className="flex flex-col items-center space-y-2.5">
            <div className="strata-skeleton h-5 w-28 rounded-full bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-10 w-56 max-w-full rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-4 w-48 max-w-full rounded-lg bg-[var(--strata-bg-elevated)]" />
          </div>
          <div className="grid grid-cols-2 gap-2.5">
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
          </div>
        </div>
      </div>
    </div>
  );
}
