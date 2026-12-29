import { Component, type ReactNode } from 'react'

import { ErrorMessage } from './ErrorMessage'

interface Props {
  children: ReactNode
  message?: string
}

/**
 * Catches rendering errors, including a lazy chunk that no longer exists because a new version was deployed.
 * Reloading is the only fix for that, and the user has to sign in again since the token is kept in memory.
 */
export class ErrorBoundary extends Component<Props, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    return <ErrorMessage message={this.props.message ?? 'This page could not be loaded. Reload to try again.'} />
  }
}
