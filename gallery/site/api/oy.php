<?php
// Votes. GET ?oylayan=<id> -> {sayilar:{theme:n}, benim:[theme...]}; POST tema, oylayan, islem=ver|geri.
// "oylayan" is a random id made by the browser or the TV app; it is stored only as a salted hash.
declare(strict_types=1);
require __DIR__ . '/_ortak.php';

$oylayan = (string) ($_REQUEST['oylayan'] ?? '');
if ($oylayan !== '' && !preg_match('/^[A-Za-z0-9-]{8,64}$/', $oylayan)) hata('Geçersiz cihaz kimliği.', 'Bad device id.');
$ben = $oylayan === '' ? '' : ozet('oy:' . $oylayan);

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $tema = (string) ($_POST['tema'] ?? '');
    $islem = (string) ($_POST['islem'] ?? 'ver');
    if ($ben === '') hata('Cihaz kimliği gerekli.', 'A device id is needed.');
    if (!in_array($tema, tema_kimlikleri(), true)) hata('Bu tema galeride yok.', 'This theme is not in the gallery.', 404);
    if (!in_array($islem, ['ver', 'geri'], true)) hata('Geçersiz işlem.', 'Bad action.');
    sinir('oy', 120, 3600);
    $sayi = kilitle('oylar.json', function (array $d) use ($tema, $ben, $islem) {
        $d[$tema] = $d[$tema] ?? [];
        if ($islem === 'ver') $d[$tema][$ben] = 1; else unset($d[$tema][$ben]);
        return [$d, count($d[$tema])];
    });
    cevap(['ok' => true, 'tema' => $tema, 'sayi' => $sayi, 'oy' => $islem === 'ver']);
}

$d = json_decode((string) @file_get_contents(VERI . '/oylar.json'), true) ?: [];
$sayilar = [];
$benim = [];
foreach ($d as $tema => $oylar) {
    $sayilar[$tema] = count($oylar);
    if ($ben !== '' && isset($oylar[$ben])) $benim[] = $tema;
}
cevap(['ok' => true, 'sayilar' => $sayilar, 'benim' => $benim]);
