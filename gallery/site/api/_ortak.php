<?php
// Shared helpers for the Sedir theme gallery API. Nothing here stores a raw IP address or device id:
// both are hashed with a random per-site salt before they touch the disk.
declare(strict_types=1);

const VERI = __DIR__ . '/../veri';
const BEKLEYEN = __DIR__ . '/../bekleyen';
const INDEX = __DIR__ . '/../index.json';

function cevap(array $data, int $code = 200): void {
    http_response_code($code);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    header('X-Content-Type-Options: nosniff');
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function hata(string $tr, string $en, int $code = 400): void {
    cevap(['ok' => false, 'hata' => $tr, 'error' => $en], $code);
}

function tuz(): string {
    $f = VERI . '/tuz.txt';
    if (!is_file($f)) {
        if (!is_dir(VERI)) mkdir(VERI, 0750, true);
        file_put_contents($f, bin2hex(random_bytes(32)), LOCK_EX);
    }
    return trim((string) file_get_contents($f));
}

function ozet(string $s): string { return substr(hash_hmac('sha256', $s, tuz()), 0, 24); }

function ip_ozet(): string { return ozet('ip:' . ($_SERVER['REMOTE_ADDR'] ?? '')); }

/** Runs $fn on a JSON file under an exclusive lock and saves what it returns. */
function kilitle(string $name, callable $fn) {
    if (!is_dir(VERI)) mkdir(VERI, 0750, true);
    $h = fopen(VERI . '/' . $name, 'c+');
    if (!$h) hata('Sunucu yazamıyor.', 'The server cannot write.', 500);
    flock($h, LOCK_EX);
    $raw = stream_get_contents($h);
    $data = $raw ? (json_decode($raw, true) ?: []) : [];
    [$data, $out] = $fn($data);
    ftruncate($h, 0);
    rewind($h);
    fwrite($h, json_encode($data, JSON_UNESCAPED_SLASHES));
    fflush($h);
    flock($h, LOCK_UN);
    fclose($h);
    return $out;
}

/** At most $max actions of $kind per IP in $window seconds. */
function sinir(string $kind, int $max, int $window): void {
    $now = time();
    $ok = kilitle('sinir.json', function (array $d) use ($kind, $max, $window, $now) {
        $key = $kind . ':' . ip_ozet();
        $times = array_values(array_filter($d[$key] ?? [], fn($t) => $t > $now - $window));
        foreach ($d as $k => $v) if (!$v || max($v) < $now - 86400) unset($d[$k]);   // forget old entries
        if (count($times) >= $max) return [$d, false];
        $times[] = $now;
        $d[$key] = $times;
        return [$d, true];
    });
    if (!$ok) hata('Çok sık denendi, biraz sonra tekrar dene.', 'Too many tries; try again later.', 429);
}

/** Trims user text without depending on mbstring (some hosts lack it). */
function kisalt(string $s, int $n): string {
    $s = trim(strip_tags($s));
    return function_exists('mb_substr') ? mb_substr($s, 0, $n) : (string) iconv_substr($s, 0, $n, 'UTF-8');
}

function tema_kimlikleri(): array {
    $j = json_decode((string) @file_get_contents(INDEX), true);
    return array_map(fn($t) => $t['id'], $j['themes'] ?? []);
}
