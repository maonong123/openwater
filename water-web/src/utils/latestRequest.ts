interface RequestCallbacks<T> {
  onStart?: () => void
  onSuccess: (data: T) => void
  onError?: (error: unknown) => void
  onFinally?: () => void
}

export function createLatestRequest() {
  let sequence = 0
  let disposed = false

  return {
    async run<T>(request: () => Promise<T>, callbacks: RequestCallbacks<T>): Promise<void> {
      if (disposed) return
      const current = ++sequence
      callbacks.onStart?.()
      try {
        const data = await request()
        if (current === sequence) callbacks.onSuccess(data)
      } catch (error) {
        if (current === sequence) callbacks.onError?.(error)
        throw error
      } finally {
        if (current === sequence) callbacks.onFinally?.()
      }
    },
    dispose() {
      disposed = true
      sequence++
    }
  }
}
