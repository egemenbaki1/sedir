#!/bin/sh
# Renders the Sinema beam loop into home/src/main/assets/loops/:
#   huzme.mp4        1920x1080 H.264 High, 8-bit   (every TV)
#   huzme-2160p.mp4  3840x2160 HEVC Main10         (used only on a 4K screen with a hardware HEVC Main10 decoder)
#   huzme.jpg        the first frame, the poster shown before the video starts
# Needs python with numpy and pillow, and ffmpeg with libx264 and libx265.
set -e
cd "$(dirname "$0")"
OUT=../../home/src/main/assets/loops
python render.py 3840 2160 video | ffmpeg -v error -y -f rawvideo -pix_fmt rgb48le -s 3840x2160 -r 30 -i - \
  -vf "scale=out_color_matrix=bt709:out_range=tv:flags=accurate_rnd+full_chroma_int,format=yuv420p10le" \
  -c:v libx265 -preset slow -crf 4 -profile:v main10 \
  -x265-params "keyint=60:min-keyint=60:aq-mode=3:aq-strength=1.1:psy-rd=1.0:deblock=-1,-1:no-sao=1:rd=4:log-level=error:colorprim=bt709:transfer=bt709:colormatrix=bt709:range=limited" \
  -tag:v hvc1 -an -movflags +faststart "$OUT/huzme-2160p.mp4"
python render.py 1920 1080 video | ffmpeg -v error -y -f rawvideo -pix_fmt rgb48le -s 1920x1080 -r 30 -i - \
  -vf "scale=out_color_matrix=bt709:out_range=tv:flags=accurate_rnd+full_chroma_int,format=yuv420p" \
  -c:v libx264 -preset veryslow -crf 12 -tune grain -profile:v high -level 4.1 -g 60 -keyint_min 60 \
  -color_primaries bt709 -color_trc bt709 -colorspace bt709 -an -movflags +faststart "$OUT/huzme.mp4"
python render.py 1920 1080 still 0 "$OUT/huzme.png"
python -c "from PIL import Image; Image.open('$OUT/huzme.png').convert('RGB').save('$OUT/huzme.jpg', quality=95, subsampling=0)"
rm "$OUT/huzme.png"
echo done
