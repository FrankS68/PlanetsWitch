# Planetswitchin ohje
<!--
Finnish version of hilfe.md: same topics in the same order. The line “Seiten: …” stays as it is, it
names the routes and is not shown.
-->

## Alkuun pääseminen

Planetswitch analysoi **planets.nu**-palvelun pelejä ja pelaajia. Valikon sivut:

- **Parhaat upseerit:** kunkin rodun parhaat ja heidän arvojensa kehitys
- **Peliluettelo** ja **Pelaajaluettelo:** kaikki ladatut pelit ja pelaajat
- **Konstellaatiot:** kuka oli kenenkin kanssa missäkin pelissä, graafina
- **Pelaajaparit:** ketkä ovat pelanneet yhdessä erityisen usein
- **Pelaaja-analyysi** ja **Pelianalyysi:** valmiit analyysit luettavaksi

Tiedot ja analyysit avautuvat **välilehtenä oikealle** sivun viereen. Välilehdet pysyvät auki, kun
siirryt valikossa eteenpäin, kunnes suljet ne painikkeella **X**.

Puhelimessa valikko on vasemman yläkulman painikkeen takana. Siellä analyysit peittävät sivun; oikean
yläkulman painikkeilla **Takaisin** ja **Analyysit** vaihdat niiden välillä.

**Kielen** valitset valikon alaosasta. Vaihto lataa sivun uudelleen ja sulkee avoimet välilehdet.
Aletheian kirjoittamat tekstit ovat saatavilla vain saksaksi.

Jos kirjaudut Discordilla tai muulla palvelulla, voit **yhdistää planets-tilisi** valikon alaosassa. Sitä varten
kirjoitat hetkeksi koodin planets.nu-profiilisi kuvaukseen; salasanaasi et tarvitse. Sen jälkeen näet
myös omat pelisi ja oman post mortem -analyysisi.

## Parhaat upseerit
Seiten: "", topofficers

Valitse ylhäältä **Rotu**: taulukko näyttää tämän rodun nykyiset parhaat upseerit ja sen alla oleva kaavio
heidän kehityksensä. Kohdassa **Arvo** päätät, mitä kaavio näyttää: luokitus, sijoitus, kokemus vai
upotettu tonnisto.

Jokaisella rivillä:

- **Graafi** näyttää pelaajan konstellaatioissa.
- **Pelit** näyttää hänen pelinsä peliluettelossa.
- Sarakkeen **Pelaaja-analyysi** painike avaa hänen analyysinsä välilehteen.

## Pelien etsiminen ja katselu
Seiten: Games, details

- **Haku:** **Peliluettelon** hakukenttä hakee nimestä ja tilasta, esim. ”Finished” löytää päättyneet pelit.
- **Lajittelu:** napsauta sarakkeen otsikkoa.
- **Tiedot:** Pelin napsautus avaa kuvauksen, pelaajat ja kaikki tiedot välilehteen. Ne haetaan
  tuoreina palvelusta planets.nu, mikä kestää muutaman sekunnin.
- **Pelaajamatriisi** on tietojen toinen välilehti (katso oma aiheensa).
- Muut välilehdet näyttävät pelin tapahtumat, pistetaulukon ja kaaviot.

Jos tulet parhaista upseereista painikkeella **Pelit**, näet vain tämän pelaajan pelit. **näytä kaikki
pelit** poistaa rajauksen.

## Pelin pisteet ja kaaviot
Seiten: rawscores, shipscores, ScoreShipss, events

Napsauta peliä **Peliluettelossa** ja valitse tiedoista välilehti. Tiedot haetaan palvelusta planets.nu
ensimmäisellä napsautuksella, mikä kestää muutaman sekunnin.

- **Pelin pisteet:** planeetat, tähtitukikohdat, sota-alukset ja rahtialukset vuoroittain ja paikoittain
- **Planeetta-, sota-alus-, rahtialus-** ja **tähtitukikohtakaavio:** sama arvo kaikille paikoille kaaviona
- **Pelin tapahtumat:** mitä tapahtui milloin, esim. liittymiset, liitot, luovutukset ja voitto; uusin on ylimpänä

Kaavioissa **piste ja nimi** tarkoittaa: tästä eteenpäin paikalla pelaa joku toinen. **Katkoviiva**
tarkoittaa: paikka oli tyhjä.

## Pelaajien etsiminen
Seiten: players

**Pelaajaluettelo** näyttää kaikki ladatut pelaajat. Otsikon napsautus lajittelee. Sarakkeen
**Pelaaja-analyysi** painike avaa analyysin välilehteen; jos sitä ei vielä ole, se luodaan ensin.

Puuttuuko pelaaja? Etsi **Konstellaatioista** peli, jossa hän on mukana, napsauta sitä hiiren oikealla
painikkeella ja valitse **Lataa pelaajat**.

## Konstellaatiot: graafin lukeminen
Seiten: graph

Graafi yhdistää pelaajat, pelit ja parhaat upseerit. Avattaessa se näyttää näkymän
**Omat pelit**: sinut ja pelisi viimeisten kahdentoista kuukauden ajalta. Puuttuvat pelit sovellus lataa
palvelusta planets.nu.

Ylhäällä hakujen luettelossa on myös **Parhaat upseerit**: kunkin rodun kolme ensimmäistä ja pelit, joissa
useampi heistä on kohdannut. Sivu alkaa siitä, jos et ole kirjautunut
planets.nu-tilillä etkä ole yhdistänyt sellaista.

- **Keltaiset** pelit ovat päättyneet, **vihreät** eivät. Parhaat upseerit ovat violetteja kolmioita.
- **Viiva** pelaajasta päättyneeseen peliin näyttää, miten peli päättyi hänen osaltaan: **kulta** voitti,
  **sininen** selvisi loppuun, **punainen** hävisi tai lähti aiemmin, **harmaa** ei tiedossa.
- **Liikuttaminen:** vedä hiiren painike painettuna, zoomaa hiiren rullalla.
- **Pelit alkaen:** näyttää vain tästä päivästä alkaen luodut pelit (näkymässä **Omat pelit**
  kaksitoista kuukautta, näkymässä **Parhaat upseerit** kuusi). Tyhjennä kenttä nähdäksesi kaikki.

**Hiiren oikea painike pelin päällä:** lataa pelaajat, avaa pisteet, näytä tiedot, lataa arkisto.
Omissa päättyneissä peleissäsi on myös **Oma post mortem**.

**Hiiren oikea painike pelaajan päällä:** lataa käynnissä olevat pelit tai koko historia, arkistoi päättyneet
pelit, avaa pelaaja-analyysi.

Näin ladatut tiedot lisätään graafiin. Jos näet sen jälkeen odotettua vähemmän, syynä on usein kentän
**Pelit alkaen** päivämäärä.

## Konstellaatiot: suodattaminen ja hakujen tallennus
Seiten: graph

Painike **Suodatin** avaa ehdot.

1. Lisää **+ Ehto** ja valitse nimiö, ominaisuus, operaattori ja arvo, esim. `Player`, `name`, `=` ja
   nimi. Erota `IN`-ehdossa useat arvot pilkuilla.
2. **+ Ryhmä** yhdistää ehtoja sanoilla JA tai TAI.
3. **Käytä** näyttää tuloksen.

Huomioi pelaajien nimissä isot ja pienet kirjaimet. Näin nimetyille pelaajille sovellus lataa myös heidän
uusimmat pelinsä palvelusta planets.nu.

**Tallennus:** kirjoita suodattimeen nimi ja valitse **Tallenna**. Haut ovat yksityisiä; kun valitset
**Julkinen**, kaikki näkevät ne. Saat ne takaisin ylhäältä kohdasta **Tallennettu haku**.

## Pelaajaparit
Seiten: playerpairs

Näyttää, ketkä kaksi pelaajaa olivat usein samoissa peleissä.

- **Yhteisiä pelejä vähintään** määrää, mistä alkaen pari näytetään.
- **Pelaaja** rajaa luettelon nimeen, osa nimestä riittää.
- **Parin** napsautus näyttää yhteiset pelit sekä kummankin rodun ja sijoituksen, **pelin** napsautus
  sen tiedot.

Mukaan lasketaan vain tietokantaan ladatut pelaajat. Luku ei kerro, olivatko he liittolaisia.

## Pelaajamatriisi: kuka tuntee kenet?
Seiten: playermatrix, details

Matriisi näyttää yhdestä pelistä, ketkä sen pelaajista ovat jo pelanneet yhdessä. Löydät sen pelin tietojen
toisena välilehtenä.

- Luku laskee muut pelit, joissa molemmat olivat mukana **samaan aikaan**.
- Luvun napsautus luettelee nämä pelit voittajineen. Pelin napsautus avaa sen tiedot ja pelianalyysit.
- **?** tarkoittaa: pelaajan historiaa ei voitu ladata.

Anonyymeissä peleissä nimet eivät ole tiedossa, joten matriisi jää tyhjäksi.

## Pelaaja-analyysi
Seiten: playeranalysis, players

Pelaajan napsautus luettelossa avaa hänen analyysinsä välilehteen. Siinä on kolme osaa:

- **Yleiskatsaus:** viimeisten päättyneiden pelien tulokset ja kulku. Kohdassa **Pelin kulku** valitset
  pelin, kohdassa **Arvot** siihen liittyvän kaavion.
- **Syväanalyysi:** miten pelaaja kirjoittaa ja pelaa, Aletheian arvio ja vastaukset vakiokysymyksiin
- **Dialogit:** kaikki pelin viestit aikajärjestyksessä, ristiriitoineen ja poikkeavuuksineen

Jos pelaaja ei ole luettelossa, analyysin painike löytyy **Pelaajaluettelosta**, **Parhaista
upseereista** ja pelin tiedoista.

**Aletheia** on tekoäly, joka kirjoittaa arviot. Se voi erehtyä; vieressä olevat luvut tulevat
vuorotiedoista. Se kirjoittaa saksaksi.

## Pelianalyysi
Seiten: analysis

Arvioi huippu-upseerin vuorot yhdessä pelissä. Pelin napsautus luettelossa avaa analyysin
välilehteen:

- **Talous:** kaivokset, tehtaat, planeetat, raha ja mineraalit vuoroittain
- **Teknologia:** milloin mitäkin tähtitukikohtaa parannettiin
- **Alukset:** mitä rakennettiin ja millä varustuksella
- **Aluskauppa:** kuka luovutti mitä aluksia kenelle, haluttaessa myös kaapatut
- **Voittopisteet** (vain Victory Score -peleissä): kaikkien pisteet ja kenellä mikin titteli oli milloin
- **Yhteydet** ja **Viestit:** kuka kirjoitti kenelle ja milloin

## Post mortem: miksi peli päättyi näin?
Seiten: details, Games, playeranalysis

**Päättyneissä** peleissä tietojen pelaajataulukossa on sarake **Post mortem**. **näytä** avaa
valmiin, **luo …** tarjoaa mahdollisuuden tehdä sellaisen.

Kaksi lyhyempää tietä: napsauta **Konstellaatioissa** omaa päättynyttä peliä hiiren oikealla painikkeella ja valitse
**Oma post mortem**, tai käytä **Pelaaja-analyysissä** pelin nimen vieressä olevaa saraketta **Post mortem**.

Se kuvaa, mitkä kehityskulut johtivat tulokseen, miten päävastustajat toimivat ja oliko pelaajaa vastaan liittouma.
Sitä varten luetaan myös päävastustajien vuorot ja viestit, jotka ovat avoimia pelin päätyttyä. Vanhemmat post mortemit
saavat nämä osat vasta painikkeella **Luo uudelleen**.

Se näyttää myös käännekohdat, mikä meni hyvin, mikä maksoi pelin ja mitä voisi ensi kerralla tehdä toisin,
sekä vertailun voittajiin ja vastustajiin ja menetetyt alukset ja planeetat.

Post mortemit, pelaajakansiot ja dialogien arviointi kestävät muutaman minuutin. Vain ylläpitäjät
käynnistävät pelaajakansiot ja arvioinnit. Voit itse luoda post mortemeja omista päättyneistä peleistäsi, yhden
päivässä, kun ylläpitäjä on sallinut sen sinulle. Jos kirjaudut Discordilla, myös planets-tilisi on oltava yhdistetty.

## Tämä on tyhmää: toiveiden lähettäminen
Seiten: wuensche

Häiritseekö jokin, puuttuuko jotain tai onko jokin epäselvää? Napsauta valikon alaosasta **Tämä on tyhmää**,
kirjoita asia lyhyesti ja lähetä se. Sivu, jolla olet, ja nimesi lähetetään mukana.

Kohdassa **Omat toiveet** näet, mitä olet lähettänyt ja mikä on tilanne:

- **kirjattu:** saapunut, mutta sitä ei ole vielä luotu tehtäväksi
- **avoin:** tehtävälistalla
- **valmis:** tehty

## Syväanalyysin kysymykset (vain ylläpitäjille)
Seiten: vertiefung-fragen

Jokainen pelaajakansio pelaaja-analyysin välilehdellä **Syväanalyysi** vastaa näihin kysymyksiin. Kirjoita uusi
kysymys ylhäällä olevaan kenttään ja valitse **Lisää kysymys**: Aletheia vastaa siihen seuraavilla ajokerroillaan.

## Käyttäjien, kirjautumisen ja toiveiden asetukset (vain ylläpitäjille)
Seiten: admin

- **Käyttäjät:** hyväksy uudet tilit (aluksi näkyvät vain odottavat, muut valintaruuduilla ”Aktiivinen” ja ”Estetty”), vaihda rooli, estä, liitä planets-tili Discord-kirjautumiseen,
  salli yksittäisille käyttäjille post mortemit omista peleistään
- **Kirjautuminen:** anna Discordin ja muiden palvelujen tunnistetiedot, poista Planets.nu-kirjautuminen
  käytöstä tai ota se käyttöön. Poistaminen vaatii ylläpitäjän, joka voi vielä kirjautua toisella palvelulla
- **Toiveet (Vikunja):** anna Vikunjan osoite, projekti ja API-tunniste, niin jokaisesta toiveesta tulee
  tehtävä. Ilman Vikunjaa toiveet näkyvät vain kohdassa **Omat toiveet**. Sieltä ne voi lähettää
  myöhemmin.
