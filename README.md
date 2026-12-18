# commit

Med commit kan IT-sektionen på Chalmers publicera event, ta emot anmälningar och hantera köer.

## Prova med Docker

Du behöver bara Docker. Kör följande från projektets rot för att starta appen och en PostgreSQL-databas med [exempeldata](preview/seed.sql).

```bash
docker build -f preview/Dockerfile -t commit-preview .
docker run --rm -p 127.0.0.1:3000:3000 commit-preview
```

Öppna [startsidan](http://localhost:3000/) när appen har startat. Du kan logga in som testanvändare utan Gamma-konto.

Stoppa appen med `Ctrl+C`. Då försvinner dina ändringar. Kör `docker run` igen för att börja om med samma exempeldata.
