# App do Gustavo Henrique 🚗🎵

App de músicas para o Gustavo (instala na tela do celular como app).
Desenvolvido por Adriano Dias e Claude (Anthropic).

## IMPORTANTE: fotos e ícones
As fotos (`fotos/`) e os ícones (`icons/`) NÃO estão no GitHub (fotos do Gustavo não ficam públicas).
Eles estão no arquivo **app-gustavo.zip** que o Claude entregou. Use o ZIP para subir na hospedagem.

## Como colocar na hospedagem (cPanel)
1. No cPanel, abra o **Gerenciador de Arquivos**, crie a pasta `public_html/gustavo` e envie o `app-gustavo.zip`. Extraia lá dentro.
2. Abra `config.php` e **troque a senha** do painel.
3. Pastas `musicas`, `fotos`, `capas` e `data` precisam de permissão de escrita (755).

## Endereços
- App: `https://acoplay.com/gustavo/`
- Painel (subir músicas e fotos): `https://acoplay.com/gustavo/painel.php`

## Instalar no celular do Gustavo
Abra o app no Chrome → menu ⋮ → **Adicionar à tela inicial** / **Instalar app**.
A música continua tocando com a tela bloqueada (controles aparecem na tela de bloqueio).

## Trocar o ícone
Substitua `icons/icon-192.png`, `icons/icon-512.png` e `icons/icon-maskable.png`.
