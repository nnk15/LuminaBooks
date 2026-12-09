import { Component, type ErrorInfo, type ReactNode } from "react";

interface ErrorBoundaryProps {
  children: ReactNode;
}

interface ErrorBoundaryState {
  hasError: boolean;
}

export default class ErrorBoundary extends Component<
  ErrorBoundaryProps,
  ErrorBoundaryState
> {
  state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error("Unhandled UI error caught by ErrorBoundary:", error, info);
  }

  private handleReload = () => {
    window.location.reload();
  };

  private handleGoHome = () => {
    window.location.href = "/";
  };

  render() {
    if (this.state.hasError) {
      return (
        <div className="customer-theme min-h-screen flex items-center justify-center bg-background text-on-background px-4 py-12 font-sans">
          <div className="w-full max-w-lg rounded-2xl border border-outline-variant bg-surface p-6 sm:p-8 text-center shadow-md space-y-5">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-error/10 text-error font-serif text-2xl font-bold">
              !
            </div>
            <h1 className="font-serif text-2xl font-bold text-primary">
              Đã xảy ra lỗi hiển thị
            </h1>
            <p className="text-sm text-on-surface-variant leading-relaxed">
              Rất tiếc, trang gặp sự cố ngoài ý muốn. Bạn có thể tải lại trang
              hoặc quay về trang chủ để tiếp tục mua sắm.
            </p>
            <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-2">
              <button
                type="button"
                onClick={this.handleReload}
                className="w-full sm:w-auto rounded-lg bg-primary px-6 py-2.5 text-sm font-semibold text-on-primary hover:bg-primary-container transition"
              >
                Tải lại trang
              </button>
              <button
                type="button"
                onClick={this.handleGoHome}
                className="w-full sm:w-auto rounded-lg border border-outline px-6 py-2.5 text-sm font-semibold text-on-surface-variant hover:border-primary hover:text-primary transition"
              >
                Về trang chủ
              </button>
            </div>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
