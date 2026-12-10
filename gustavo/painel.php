<?php
require __DIR__ . '/config.php';
session_start();

if (isset($_GET['sair'])) { session_destroy(); header('Location: painel.php'); exit; }
if (isset($_POST['senha'])) {
    if (hash_equals(SENHA_PAINEL, $_POST['senha'])) { $_SESSION['ok'] = 1; }
    else { $erro = 'Senha errada'; }
}
$logado = !empty($_SESSION['ok']);
$msg = '';

if ($logado && $_SERVER['REQUEST_METHOD'] === 'POST' && isset($_POST['acao'])) {
    $musicas = ler_musicas();
    $acao = $_POST['acao'];

    if ($acao === 'add_musica' && !empty($_FILES['audio']['tmp_name'])) {
        $ext = strtolower(pathinfo($_FILES['audio']['name'], PATHINFO_EXTENSION));
        if (in_array($ext, ['mp3','m4a','ogg','wav','aac'])) {
            $arq = nome_seguro($_FILES['audio']['name']);
            move_uploaded_file($_FILES['audio']['tmp_name'], PASTA_MUSICAS . $arq);
            $capa = '';
            if (!empty($_FILES['capa']['tmp_name'])) {
                $ce = strtolower(pathinfo($_FILES['capa']['name'], PATHINFO_EXTENSION));
                if (in_array($ce, ['jpg','jpeg','png','webp'])) {
                    $c = nome_seguro($_FILES['capa']['name']);
                    move_uploaded_file($_FILES['capa']['tmp_name'], PASTA_CAPAS . $c);
                    $capa = 'capas/' . $c;
                }
            }
            $titulo = trim($_POST['titulo'] ?? '') ?: pathinfo($_FILES['audio']['name'], PATHINFO_FILENAME);
            $musicas[] = ['id' => bin2hex(random_bytes(4)), 'titulo' => $titulo,
                          'artista' => trim($_POST['artista'] ?? '') ?: 'Sampa Crew',
                          'arquivo' => 'musicas/' . $arq, 'capa' => $capa];
            salvar_musicas($musicas);
            $msg = 'Música adicionada!';
        } else { $msg = 'Formato não aceito (use mp3, m4a, ogg, wav).'; }
    }
    if ($acao === 'del_musica') {
        foreach ($musicas as $k => $m) {
            if ($m['id'] === $_POST['id']) {
                @unlink(__DIR__ . '/' . $m['arquivo']);
                if ($m['capa']) @unlink(__DIR__ . '/' . $m['capa']);
                unset($musicas[$k]);
            }
        }
        salvar_musicas($musicas); $msg = 'Música apagada.';
    }
    if ($acao === 'subir' || $acao === 'descer') {
        $musicas = array_values($musicas);
        foreach ($musicas as $i => $m) {
            if ($m['id'] === $_POST['id']) {
                $j = $acao === 'subir' ? $i - 1 : $i + 1;
                if (isset($musicas[$j])) { [$musicas[$i], $musicas[$j]] = [$musicas[$j], $musicas[$i]]; }
                break;
            }
        }
        salvar_musicas($musicas);
    }
    if ($acao === 'add_fotos' && !empty($_FILES['fotos']['name'][0])) {
        $n = 0;
        foreach ($_FILES['fotos']['tmp_name'] as $i => $tmp) {
            $e = strtolower(pathinfo($_FILES['fotos']['name'][$i], PATHINFO_EXTENSION));
            if ($tmp && in_array($e, ['jpg','jpeg','png','webp','gif'])) {
                move_uploaded_file($tmp, PASTA_FOTOS . nome_seguro($_FILES['fotos']['name'][$i])); $n++;
            }
        }
        $msg = "$n foto(s) enviada(s)!";
    }
    if ($acao === 'del_foto') {
        $f = basename($_POST['foto']);
        @unlink(PASTA_FOTOS . $f); $msg = 'Foto apagada.';
    }
    header('Location: painel.php?m=' . urlencode($msg)); exit;
}
if (isset($_GET['m'])) $msg = $_GET['m'];
?>
<!doctype html>
<html lang="pt-BR"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Painel - App do Gustavo</title>
<style>
*{box-sizing:border-box}body{font-family:system-ui,Arial;background:#101827;color:#fff;margin:0;padding:16px}
.box{background:#1c2740;border-radius:16px;padding:16px;margin:0 auto 16px;max-width:720px}
h1{text-align:center;font-size:22px}h2{margin-top:0;font-size:18px;color:#ffd23f}
input[type=text],input[type=password],input[type=file]{width:100%;padding:12px;margin:6px 0 12px;border-radius:10px;border:0;background:#0d1424;color:#fff}
button,.btn{background:#ff4d6d;color:#fff;border:0;padding:12px 18px;border-radius:10px;font-weight:bold;cursor:pointer;text-decoration:none;display:inline-block}
.mini{padding:6px 10px;font-size:13px;background:#33415c}.del{background:#c9184a}
.item{display:flex;align-items:center;gap:10px;padding:10px;border-bottom:1px solid #2a3858}
.item img{width:48px;height:48px;object-fit:cover;border-radius:8px}.item .t{flex:1}
.fotos{display:grid;grid-template-columns:repeat(auto-fill,minmax(100px,1fr));gap:8px}
.fotos div{position:relative}.fotos img{width:100%;aspect-ratio:1;object-fit:cover;border-radius:10px}
.fotos form{position:absolute;top:4px;right:4px}.msg{background:#2d6a4f;padding:10px;border-radius:10px;text-align:center}
small{color:#9aa7c7}
</style></head><body>
<h1>🚗 Painel do App do Gustavo 🎵</h1>
<?php if (!$logado): ?>
<div class="box"><form method="post">
<h2>Entrar</h2><?php if (!empty($erro)) echo "<p style='color:#ff8fa3'>$erro</p>"; ?>
<input type="password" name="senha" placeholder="Senha" autofocus><button>Entrar</button>
</form></div>
<?php else: $musicas = ler_musicas(); $fotos = listar_fotos(); ?>
<?php if ($msg) echo '<div class="box msg">' . htmlspecialchars($msg) . '</div>'; ?>
<div class="box"><h2>➕ Adicionar música</h2>
<form method="post" enctype="multipart/form-data"><input type="hidden" name="acao" value="add_musica">
<label>Arquivo da música (mp3)</label><input type="file" name="audio" accept="audio/*" required>
<label>Nome da música</label><input type="text" name="titulo" placeholder="Ex: Nome da música">
<label>Artista</label><input type="text" name="artista" value="Sampa Crew">
<label>Capa (opcional — se não pôr, usa uma foto aleatória)</label><input type="file" name="capa" accept="image/*">
<button>Enviar música</button></form></div>

<div class="box"><h2>🎵 Músicas (<?= count($musicas) ?>)</h2>
<?php foreach ($musicas as $m): ?>
<div class="item"><?php if ($m['capa']): ?><img src="<?= htmlspecialchars($m['capa']) ?>"><?php endif; ?>
<div class="t"><b><?= htmlspecialchars($m['titulo']) ?></b><br><small><?= htmlspecialchars($m['artista']) ?></small></div>
<?php foreach (['subir'=>'⬆','descer'=>'⬇'] as $a=>$s): ?>
<form method="post"><input type="hidden" name="acao" value="<?= $a ?>"><input type="hidden" name="id" value="<?= $m['id'] ?>"><button class="mini"><?= $s ?></button></form>
<?php endforeach; ?>
<form method="post" onsubmit="return confirm('Apagar esta música?')"><input type="hidden" name="acao" value="del_musica"><input type="hidden" name="id" value="<?= $m['id'] ?>"><button class="mini del">🗑</button></form>
</div>
<?php endforeach; if (!$musicas) echo '<small>Nenhuma música ainda.</small>'; ?>
</div>

<div class="box"><h2>📸 Fotos (<?= count($fotos) ?>)</h2>
<form method="post" enctype="multipart/form-data"><input type="hidden" name="acao" value="add_fotos">
<input type="file" name="fotos[]" accept="image/*" multiple required><button>Enviar fotos</button></form><br>
<div class="fotos"><?php foreach ($fotos as $f): ?>
<div><img src="<?= htmlspecialchars($f) ?>" loading="lazy">
<form method="post" onsubmit="return confirm('Apagar foto?')"><input type="hidden" name="acao" value="del_foto"><input type="hidden" name="foto" value="<?= htmlspecialchars(basename($f)) ?>"><button class="mini del">✕</button></form></div>
<?php endforeach; ?></div></div>
<div class="box" style="text-align:center"><a class="btn mini" href="./">Abrir o app</a> <a class="btn mini" href="?sair=1">Sair</a></div>
<?php endif; ?>
</body></html>
