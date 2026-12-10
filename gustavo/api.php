<?php
require __DIR__ . '/config.php';
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
echo json_encode(['musicas' => ler_musicas(), 'fotos' => listar_fotos()], JSON_UNESCAPED_UNICODE);
