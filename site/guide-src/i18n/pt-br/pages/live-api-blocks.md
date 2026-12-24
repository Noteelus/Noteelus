# Dados da web ao vivo (blocos API)

Um bloco `api` permite que uma nota busque dados JSON ao vivo de um endereço `https://` **somente quando você clica em atualizar (↻)**, como consultar a previsão do tempo dentro de uma nota de viagem e exibir qualquer campo no seu texto ou em tabelas.

::media{light="/assets/guide/guide-api-blocks.jpg?v=2" dark="/assets/guide/guide-api-blocks-dark.jpg?v=2" alt="Bloco API ao vivo no Noteelus exibindo o clima atualizado de Lisboa e o resultado formatado" caption="Bloco API do Open-Meteo atualizado diretamente na nota, com campos reutilizados em fórmulas e no texto."}

## Exemplo: previsão do tempo ao vivo no destino

O Open-Meteo é gratuito e não precisa de chave de API. Adicione este bloco a uma nota de viagem:

````markdown
```api lisbon
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

Agora em Lisboa faz **$lisbon.current.temperature_2m °C** com vento a **$lisbon.current.wind_speed_10m km/h**.
````

- **Sob demanda e seguro offline**: Nada roda em segundo plano. Quando você está sem internet, o bloco informa falta de conexão e o restante da nota continua funcionando normalmente.
- **Somente HTTPS**: Endereços `http://` sem criptografia são recusados.

## Parâmetros dinâmicos a partir de campos da nota

Você pode inserir variáveis da mesma nota dentro da URL usando `${...}`:

````markdown
::var[Latitude]{lat=35.68}
::var[Longitude]{lon=139.69}

```api forecast
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## Chaves de API locais no dispositivo (`{{key}}`)

Nunca cole uma chave de API privada diretamente em uma nota Markdown:

1. Salve a chave uma vez no armazenamento local de chaves do Noteelus no seu dispositivo, vinculada estritamente a um único domínio de destino (por exemplo `api.example.com`).
2. Referencie a chave com segurança usando `{{my_key}}` em um cabeçalho ou URL:

````markdown
```api metrics
GET https://api.example.com/v1/summary
Authorization: Bearer {{my_key}}
```
````

O Noteelus verifica se a chave está vinculada a `api.example.com` antes de enviar e nunca grava o segredo no texto da nota nem nos arquivos sincronizados.
