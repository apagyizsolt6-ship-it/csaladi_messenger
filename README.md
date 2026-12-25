# Családi Messenger

Zárt, családi csevegő Androidra: közös és kettes beszélgetés, képek, hangüzenet,
reakciók, "Látta" jelzés, egyszeri helyküldés. Android 8-tól működik.

## Beállítás (egyszer kell)

1. **Firebase-projekt**: https://console.firebase.google.com → *Projekt hozzáadása*.
   Maradjon az ingyenes **Spark** csomagon, bankkártya nem kell.
2. **Belépés**: *Authentication* → *Sign-in method* → **Email/Password** bekapcsolása.
3. **Adatbázis**: *Firestore Database* → *Create database* → európai régió, *Production mode*.
4. **Szabályok**: *Firestore Database* → *Rules* → a `firestore.rules` teljes tartalmát
   másold be a meglévő helyére → **Publish**.
5. **App**: projektbeállítások → Android app hozzáadása, csomagnév: `hu.csalad.messenger`.
   A letöltött `google-services.json` a repó **app** mappájába kerüljön.
6. **Aláírókulcs**: GitHub-repó → *Settings* → *Secrets and variables* → *Actions*:
   `SIGNING_KEYSTORE_BASE64` és `SIGNING_PASSWORD`. A kulcsot őrizd meg: nélküle
   nem frissíthető a telepített app.

Ezután a CI minden feltöltésből kiadást készít a *Releases* oldalra.

## Első indítás

Te hozod létre a családot, a többiek a Beállításokban lévő **Meghívó küldése** gombbal
kapnak letöltési linket és kódot. A családot a telepítés után rögtön hozd létre, mert
aki először teszi, az lesz a kezelője.

## Tudnivalók

- A repónak nyilvánosnak kell lennie a beépített frissítőhöz. A `google-services.json`
  nem jelszó, a védelmet a `firestore.rules` adja. Az aláírókulcs viszont titkos.
- Az üzenetek titkosítva utaznak, de nem végponttól végpontig: a Firebase-projekt
  tulajdonosa a konzolban elolvashatja őket.
- A képek legfeljebb 400 KB-ra tömörödnek, a hangüzenet legfeljebb 3 perc, mert külön
  fájltárhely helyett az ingyenes adatbázisba kerülnek.
- Az értesítéshez az app háttérkapcsolatot tart fenn, ezért van egy halk, állandó
  értesítése. Ha a telefon leállítja, negyedóránként akkor is ellenőriz.
