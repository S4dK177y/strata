export default function WrappedLoading() {
  return (
    <div className="mx-auto max-w-3xl space-y-5" aria-busy="true" aria-live="polite">
      {/* Toolbar */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2.5">
          <div className="strata-skeleton h-10 w-10 rounded-full bg-[var(--strata-bg-surface)]" />
          <div className="space-y-1.5">
            <div className="strata-skeleton h-6 w-48 rounded-xl bg-[var(--strata-bg-surface)]" />
            <div className="strata-skeleton h-3.5 w-36 rounded-lg bg-[var(--strata-bg-surface)]" />
          </div>
        </div>
        <div className="flex items-center gap-2">
          <div className="strata-skeleton h-10 w-24 rounded-full bg-[var(--strata-bg-surface)]" />
          <div className="strata-skeleton h-10 w-10 rounded-full bg-[var(--strata-bg-surface)]" />
          <div className="strata-skeleton h-10 w-10 rounded-full bg-[var(--strata-bg-surface)]" />
        </div>
      </div>

      {/* Progress segments */}
      <div className="flex items-center gap-1.5">
        {Array.from({ length: 9 }).map((_, idx) => (
          <div
            key={idx}
            className="strata-skeleton h-1.5 flex-1 rounded-full bg-[var(--strata-bg-surface)]"
          />
        ))}
      </div>

      {/* Main slide card */}
      <div className="flex min-h-[420px] flex-col justify-between rounded-[32px] border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] p-5 sm:min-h-[460px] sm:p-8">
        <div className="space-y-5">
          <div className="flex justify-between">
            <div className="strata-skeleton h-4 w-12 rounded-full bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-4 w-12 rounded-full bg-[var(--strata-bg-elevated)]" />
          </div>
          <div className="space-y-2">
            <div className="strata-skeleton h-3.5 w-28 rounded-full bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-10 w-64 max-w-full rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-4 w-52 max-w-full rounded-lg bg-[var(--strata-bg-elevated)]" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
            <div className="strata-skeleton h-24 rounded-2xl bg-[var(--strata-bg-elevated)]" />
          </div>
        </div>
        <div className="flex justify-between border-t border-[var(--strata-border-subtle)] pt-4">
          <div className="strata-skeleton h-10 w-24 rounded-full bg-[var(--strata-bg-elevated)]" />
          <div className="strata-skeleton h-10 w-28 rounded-full bg-[var(--strata-bg-elevated)]" />
        </div>
      </div>
    </div>
  );
}
