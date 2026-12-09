import React from "react";
import { Menu } from "lucide-react";

interface HeaderProps {
  title: string;
  onMenuToggle?: () => void;
}

export function Header({ title, onMenuToggle }: HeaderProps) {
  return (
    <header className="sticky top-0 z-40 bg-surface/80 backdrop-blur-md border-b border-outline-variant h-16 px-6 flex items-center w-full">
      <div className="flex items-center gap-4">
        <button
          type="button"
          onClick={onMenuToggle}
          aria-label="Mở menu quản trị"
          className="md:hidden text-on-surface p-1.5 rounded-lg hover:bg-surface-variant/40 transition-colors"
        >
          <Menu size={24} />
        </button>

        <h1 className="text-xl font-bold text-on-surface">
          {title ? ` ${title}` : ""}
        </h1>
      </div>
    </header>
  );
}
