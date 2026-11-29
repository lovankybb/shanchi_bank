import shanchiLogo from '../assets/shanchi_logo.svg';

interface BrandMarkProps {
  size?: number;
  className?: string;
  alt?: string;
}

export function BrandMark({ size = 58, className = '', alt = '' }: BrandMarkProps) {
  return (
    <img
      src={shanchiLogo}
      alt={alt}
      width={size}
      height={size}
      decoding="async"
      className={`block shrink-0 object-contain select-none ${className}`.trim()}
    />
  );
}

const EMBLEM_CONFIG = {
  sm: { containerClass: 'h-[44px] w-[44px]', iconSize: 44 },
  lg: { containerClass: 'h-[64px] w-[64px]', iconSize: 64 },
} as const;

/**
 * Circular brand emblem shared across auth headers and the portal topbar.
 */
export function BrandEmblem({ size = 'lg' }: { size?: 'sm' | 'lg' }) {
  const { containerClass, iconSize } = EMBLEM_CONFIG[size];
  return (
    <div className={`${containerClass} flex shrink-0 items-center justify-center`}>
      <BrandMark size={iconSize} className="h-full w-full" />
    </div>
  );
}
