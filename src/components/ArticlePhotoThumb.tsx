import { ImageOff } from "lucide-react";
import { useEffect, useState } from "react";
import { isValidArticlePhotoSrc } from "../utils/articlePhoto";

interface ArticlePhotoThumbProps {
  src?: string | null;
  alt: string;
  size?: number;
  onClick?: () => void;
  title?: string;
}

export function ArticlePhotoThumb({
  src,
  alt,
  size = 40,
  onClick,
  title,
}: ArticlePhotoThumbProps) {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [src]);

  const safeSrc = !failed && isValidArticlePhotoSrc(src) ? String(src).trim() : "";

  if (!safeSrc) {
    return (
      <div
        className="article-thumb article-thumb-empty"
        style={{ width: size, height: size, minWidth: size }}
        aria-label={`Tidak ada foto untuk ${alt}`}
        title={title || "Belum ada foto"}
      >
        <ImageOff size={Math.max(12, Math.round(size * 0.42))} />
      </div>
    );
  }

  if (onClick) {
    return (
      <button
        type="button"
        className="article-thumb article-thumb-btn"
        style={{ width: size, height: size, minWidth: size }}
        onClick={onClick}
        title={title || "Lihat foto produk"}
        aria-label={`Lihat foto ${alt}`}
      >
        <img
          src={safeSrc}
          alt={alt}
          loading="lazy"
          decoding="async"
          onError={() => setFailed(true)}
        />
      </button>
    );
  }

  return (
    <div
      className="article-thumb"
      style={{ width: size, height: size, minWidth: size }}
      title={title || alt}
    >
      <img
        src={safeSrc}
        alt={alt}
        loading="lazy"
        decoding="async"
        onError={() => setFailed(true)}
      />
    </div>
  );
}
