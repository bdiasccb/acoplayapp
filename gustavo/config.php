<?php
// TROQUE A SENHA DO PAINEL AQUI
define('SENHA_PAINEL', 'gustavo2026');

define('PASTA_MUSICAS', __DIR__ . '/musicas/');
define('PASTA_FOTOS',   __DIR__ . '/fotos/');
define('PASTA_CAPAS',   __DIR__ . '/capas/');
define('ARQ_MUSICAS',   __DIR__ . '/data/songs.json');

function ler_musicas() {
    if (!file_exists(ARQ_MUSICAS)) return [];
    $j = json_decode(file_get_contents(ARQ_MUSICAS), true);
    return is_array($j) ? $j : [];
}
function salvar_musicas($lista) {
    file_put_contents(ARQ_MUSICAS, json_encode(array_values($lista), JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE));
}
function listar_fotos() {
    $out = [];
    foreach (glob(PASTA_FOTOS . '*.{jpg,jpeg,png,webp,gif,JPG,JPEG,PNG,WEBP,GIF}', GLOB_BRACE) as $f) {
        $out[] = 'fotos/' . basename($f);
    }
    sort($out);
    return $out;
}
function nome_seguro($nome) {
    $ext = strtolower(pathinfo($nome, PATHINFO_EXTENSION));
    return date('YmdHis') . '_' . bin2hex(random_bytes(3)) . '.' . preg_replace('/[^a-z0-9]/', '', $ext);
}
