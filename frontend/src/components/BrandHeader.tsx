import { BrandEmblem } from './BrandMark';

interface BrandHeaderProps {
  kicker: string;
  heading: string;
}

export function BrandHeader({ kicker, heading }: BrandHeaderProps) {
  return (
    <header>
      <div className="mb-[26px] flex items-center gap-4" aria-hidden="true">
        <span className="h-px flex-1 bg-rule" />
        <BrandEmblem size="lg" />
        <span className="h-px flex-1 bg-rule" />
      </div>

      <div className="mb-[22px] px-1">
        <p className="mb-1.5 font-serif text-[1.85rem] font-normal leading-[1.15] text-muted">{kicker}</p>
        <h1 className="font-serif text-[1.65rem] font-bold leading-[1.2] tracking-[0.03em] text-heading">
          {heading}
        </h1>
      </div>
    </header>
  );
}
