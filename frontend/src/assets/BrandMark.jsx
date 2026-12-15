export default function BrandMark({ className = 'h-8 w-8' }) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 36 36"
      fill="none"
      className={className}
      aria-hidden="true"
    >
      <defs>
        <linearGradient id="atlasHexStroke" x1="6" y1="5" x2="30" y2="31" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#22D3EE" />
          <stop offset="50%" stopColor="#3B82F6" />
          <stop offset="100%" stopColor="#8B5CF6" />
        </linearGradient>
        <radialGradient id="atlasNodeGlow" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stopColor="#22D3EE" stopOpacity="0.45" />
          <stop offset="100%" stopColor="#04070D" stopOpacity="0" />
        </radialGradient>
      </defs>
      <rect width="36" height="36" rx="9" fill="#090E1A" />
      <rect x="0.5" y="0.5" width="35" height="35" rx="8.5" stroke="url(#atlasHexStroke)" strokeOpacity="0.45" />
      <circle cx="18" cy="18" r="11" fill="url(#atlasNodeGlow)" />
      <path
        d="M10 13.5L18 8.8L26 13.5V22.5L18 27.2L10 22.5V13.5Z"
        stroke="url(#atlasHexStroke)"
        strokeWidth="1.8"
        strokeLinejoin="round"
      />
      <path
        d="M18 8.8V18M18 18L26 13.5M18 18L10 13.5M18 18V27.2"
        stroke="#94A3B8"
        strokeOpacity="0.65"
        strokeWidth="1.35"
        strokeLinecap="round"
      />
      <circle cx="18" cy="18" r="2.6" fill="#22D3EE" />
    </svg>
  );
}
