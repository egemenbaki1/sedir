<?php
// A theme sent to the gallery. It is kept in bekleyen/ (never served) until it passes the security review
// (tools/galeri/denetle.py) and is published by hand. Fields: tema (the .sedirtema file), ad, not, onay=1.
declare(strict_types=1);
require __DIR__ . '/_ortak.php';

const MAX_BYTES = 30000000;        // the TV app refuses bigger themes
const MAX_ENTRIES = 512;
const ALLOWED = ['json', 'jpg', 'jpeg', 'png', 'webp', 'mp4', 'webm', 'ttf', 'otf', 'txt'];

if ($_SERVER['REQUEST_METHOD'] !== 'POST') hata('Yalnızca gönderim.', 'POST only.', 405);
if (($_POST['onay'] ?? '') !== '1') hata('Lisans onayı gerekli.', 'Please confirm the licence.');
$f = $_FILES['tema'] ?? null;
if (!$f || ($f['error'] ?? 1) !== UPLOAD_ERR_OK) hata('Dosya alınamadı (en çok 30 MB).', 'The file did not arrive (30 MB at most).');
if ($f['size'] <= 0 || $f['size'] > MAX_BYTES) hata('Tema en çok 30 MB olabilir.', 'A theme can be 30 MB at most.');
sinir('deneme', 30, 3600);           // tries, including ones refused below

$tmp = $f['tmp_name'];
$h = fopen($tmp, 'rb');
$magic = fread($h, 4);
fclose($h);
if ($magic !== "PK\x03\x04") hata('Bu bir .sedirtema (zip) dosyası değil.', 'This is not a .sedirtema (zip) file.');

$rapor = ['zip' => 'denetlenmedi'];
$kimlik = '';
if (class_exists('ZipArchive')) {
    $z = new ZipArchive();
    if ($z->open($tmp) !== true) hata('Zip açılamadı.', 'The zip cannot be opened.');
    if ($z->numFiles > MAX_ENTRIES) hata('Temada çok fazla dosya var.', 'The theme has too many files.');
    $toplam = 0;
    $json = null;
    for ($i = 0; $i < $z->numFiles; $i++) {
        $st = $z->statIndex($i);
        $n = $st['name'];
        if ((substr($n, -1) === '/')) continue;
        if ((strpos($n, '..') !== false) || (strpos($n, '/') === 0) || (strpos($n, '\\') !== false) || (strpos($n, ':') !== false))
            hata('Geçersiz dosya adı: ' . $n, 'Bad file name: ' . $n);
        $ext = strtolower(pathinfo($n, PATHINFO_EXTENSION));
        if (!in_array($ext, ALLOWED, true)) hata('İzin verilmeyen dosya türü: ' . $n, 'File type not allowed: ' . $n);
        $toplam += $st['size'];
        if ($toplam > MAX_BYTES * 2) hata('Açılınca çok büyük.', 'Too big once unpacked.');
        if ($n === 'theme.json') {
            if ($st['size'] > 1000000) hata('theme.json çok büyük.', 'theme.json is too big.');
            $json = json_decode((string) $z->getFromIndex($i), true);
        }
    }
    $z->close();
    if (!is_array($json)) hata('theme.json eksik ya da bozuk.', 'theme.json is missing or broken.');
    $kimlik = (string) ($json['id'] ?? '');
    if (!preg_match('/^[a-z0-9-]{2,32}$/', $kimlik)) hata('Tema kimliği geçersiz.', 'The theme id is not valid.');
    if (in_array($kimlik, tema_kimlikleri(), true)) hata('Bu kimlikte bir tema zaten var; başka bir kimlik seç.', 'A theme with this id exists; pick another id.');
    $rapor = ['zip' => 'tamam', 'dosya' => $toplam];
}

if (!is_dir(BEKLEYEN)) mkdir(BEKLEYEN, 0750, true);
$bekleyen = glob(BEKLEYEN . '/*.sedirtema') ?: [];
if (count($bekleyen) >= 300) hata('İnceleme sırası dolu, sonra tekrar dene.', 'The review queue is full; try again later.', 503);
sinir('gonder', 5, 86400);           // accepted themes per day
$kod = date('Ymd') . '-' . bin2hex(random_bytes(4));
if (!move_uploaded_file($tmp, BEKLEYEN . "/$kod.sedirtema")) hata('Kaydedilemedi.', 'Could not be saved.', 500);
$ad = kisalt((string) ($_POST['ad'] ?? ''), 60);
$not = kisalt((string) ($_POST['not'] ?? ''), 500);
file_put_contents(BEKLEYEN . "/$kod.json", json_encode([
    'kod' => $kod, 'tarih' => date('c'), 'kimlik' => $kimlik, 'ad' => $ad, 'not' => $not,
    'boyut' => $f['size'], 'kaynak' => kisalt((string) ($_POST['kaynak'] ?? 'web'), 20), 'ip' => ip_ozet(), 'rapor' => $rapor,
], JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT), LOCK_EX);
cevap(['ok' => true, 'kod' => $kod]);
