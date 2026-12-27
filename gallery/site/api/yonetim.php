<?php
// Review queue for the gallery owner. Needs the key in veri/ayar.php (created once at deploy, never in Git).
//   yonetim.php?anahtar=KEY                 list themes waiting for review
//   yonetim.php?anahtar=KEY&indir=KOD       download one for tools/galeri/denetle.py
//   yonetim.php?anahtar=KEY&sil=KOD         delete one (after publishing or rejecting it)
declare(strict_types=1);
require __DIR__ . '/_ortak.php';

$ayar = VERI . '/ayar.php';
$ANAHTAR = '';
if (is_file($ayar)) require $ayar;
if (strlen($ANAHTAR) < 32 || !hash_equals($ANAHTAR, (string) ($_GET['anahtar'] ?? ''))) {
    sinir('yonetim', 10, 3600);
    hata('Yetki yok.', 'Not allowed.', 403);
}
$kod = (string) ($_GET['indir'] ?? $_GET['sil'] ?? '');
if ($kod !== '' && !preg_match('/^\d{8}-[0-9a-f]{8}$/', $kod)) hata('Geçersiz kod.', 'Bad code.');
if (isset($_GET['indir'])) {
    $p = BEKLEYEN . "/$kod.sedirtema";
    if (!is_file($p)) hata('Bulunamadı.', 'Not found.', 404);
    header('Content-Type: application/zip');
    header("Content-Disposition: attachment; filename=\"$kod.sedirtema\"");
    header('Content-Length: ' . filesize($p));
    readfile($p);
    exit;
}
if (isset($_GET['sil'])) {
    @unlink(BEKLEYEN . "/$kod.sedirtema");
    @unlink(BEKLEYEN . "/$kod.json");
    cevap(['ok' => true, 'silindi' => $kod]);
}
$liste = [];
foreach (glob(BEKLEYEN . '/*.json') ?: [] as $m) $liste[] = json_decode((string) file_get_contents($m), true);
usort($liste, fn($a, $b) => strcmp($a['kod'], $b['kod']));
cevap(['ok' => true, 'bekleyen' => $liste]);
