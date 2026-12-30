# Contenuti

App Android che propone articoli e video secondo regole scelte da chi la usa: interessi, giornali, canali, quanti contenuti al giorno, quanta varietà, dopo quanto tempo avvisare. Niente scorrimento infinito, nessun account, nessun server, nessuna statistica.

## Come sceglie

Sta tutto in `Algo.kt`. Ogni interesse, giornale e canale mette un contenuto a turno, dal più recente ("Di più": due; "Di meno": uno ogni due giri). Un posto ogni N è per qualcosa di diverso, da fonti che non si seguono e che non parla degli interessi. Restano fuori i doppioni e gli articoli che il sito dichiara a pagamento (`isAccessibleForFree`). Chi è abbonato a un giornale può mostrarli con un'opzione: si aprono sul sito, dove entra col suo account. L'app non vede la password.

## Da dove legge

- Giornali: il loro elenco pubblico (RSS, o la mappa del sito dichiarata in robots.txt), poi la pagina di ogni articolo scelto, per copertina e pagamento.
- Canali YouTube: l'elenco pubblico del canale.
- Interessi in altri giornali: Google News, senza copertina. Si può spegnere.
- Interessi in tutto YouTube: solo con una propria chiave YouTube Data API v3.

L'app si presenta col suo nome e fa al massimo quattro richieste alla volta, una lista al giorno.

## Costruire e provare

Servono JDK 21 e Android SDK 35.

    ./gradlew :app:assembleDebug
    ./gradlew :app:testDebugUnitTest            # prove, e schermate in app/build/shots
    LIVE=1 ./gradlew :app:testDebugUnitTest     # anche le fonti vere

La versione da distribuire si fa con `./gradlew :app:assembleRelease`. La chiave di firma sta fuori dal progetto; senza, si usa quella di prova. `.github/prova-telefono.py` usa l'app firmata su un telefono collegato, e GitHub lo fa su Android 8 e 15.
