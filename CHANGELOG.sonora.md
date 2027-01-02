# Sonora changelog

Sonora's own releases. `CHANGELOG.md` is upstream YMusic's.

## Unreleased

### NEW
- Folders and playlists of every source: a row with the count, the heart and the star, which narrow the list; on Plex only the star ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- Folders, playlists and a server's songs: a long press picks several songs to queue, add to a playlist or download ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- Android Auto: the device's tab has albums, artists and folders ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- Android Auto: podcasts have In progress, which goes on from where you were ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- A downloaded episode has a green check, and its menu removes the download ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))

### FIXED
- The notification keeps the heart while the song is paused ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- Songs of the phone and of YouTube offer the same menu entries in every list, search included ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))

### IMPROVED
- A long press on an album, artist or playlist in the Library opens its menu ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- Album, artist and playlist pages have the same menu whatever the source: play next, add to the end, add to a playlist, download ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- Episodes and podcasts have the same menu everywhere, with Play next ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))
- Downloads: a finished one can be played next or added to the end of the queue ([2432a96](https://github.com/Spippolo-82/Sonora/commit/2432a966d6b873ae1794a4fa0f36f288dc478bf2))

## 4.3.11

### FIXED
- Smart playlists with songs of several sources play whole from every menu, the quick mixes, the car and by voice ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Mixed and smart playlists play their downloaded songs offline, and one source down no longer stops the others ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Quick mixes of the phone stay when the server does not answer ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- A server's album or playlist opened before opens without the network too ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- The Library refreshes after a song is added to a server playlist ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Podcasts: In progress lists every episode left halfway, and the lists open without the network ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Share, Connect and podcasts, when off, disappear everywhere, the car and the settings search included ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Sources switched off in the menu are off in the car, by voice, in Auto DJ and in the Home playlists too ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Large widget: Next shows the song that really follows ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- The download notification gets its cover back after a network failure ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))

### IMPROVED
- Voice and car search ask every server that is on, and changing server refreshes the car ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Android Auto search finds the phone's albums and artists, and parts of words ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Voice plays mixed playlists by name and understands "all my favorites" ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Android Auto favorites hold up to 2000 songs ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))
- Downloaded lists start from the newest ([c974f1b](https://github.com/Spippolo-82/Sonora/commit/c974f1b0d45dda22e4bb16ecfe59f66d8130e04a))

## 4.3.10

### NEW
- Android Auto: Podcasts has Downloaded, which plays without the network ([9ef50b5](https://github.com/Spippolo-82/Sonora/commit/9ef50b5638e50d818abfb769b58f43e8b1ab5046))

### FIXED
- Search finds downloaded episodes by title, in the app and in the car ([9ef50b5](https://github.com/Spippolo-82/Sonora/commit/9ef50b5638e50d818abfb769b58f43e8b1ab5046))
- A folder's count includes the podcast episodes in it ([9ef50b5](https://github.com/Spippolo-82/Sonora/commit/9ef50b5638e50d818abfb769b58f43e8b1ab5046))
- The audio-only picture, the blurred background and the cover colors come back by themselves after a network failure ([9ef50b5](https://github.com/Spippolo-82/Sonora/commit/9ef50b5638e50d818abfb769b58f43e8b1ab5046))

### IMPROVED
- Tablet and TV: the side bar shows a song's whole cover, in a square ([9ef50b5](https://github.com/Spippolo-82/Sonora/commit/9ef50b5638e50d818abfb769b58f43e8b1ab5046))

## 4.3.9

### FIXED
- A cover that failed to load comes back by itself, in the app, the notification and the widget ([03f0911](https://github.com/Spippolo-82/Sonora/commit/03f0911e5651ee52196ba188c0d7b654b6cb526f))
- Home shelves of several rows keep their covers in line ([03f0911](https://github.com/Spippolo-82/Sonora/commit/03f0911e5651ee52196ba188c0d7b654b6cb526f))

### IMPROVED
- The mini player shows a song's whole cover, in a square ([03f0911](https://github.com/Spippolo-82/Sonora/commit/03f0911e5651ee52196ba188c0d7b654b6cb526f))

## 4.3.8

### FIXED
- Podcast episodes in playlists, restored queues and downloads keep their listening position ([2df7e64](https://github.com/Spippolo-82/Sonora/commit/2df7e6405c0664a66a7a23c29d876713994eae9b))
- Podcast episodes no longer count as music in statistics and scrobbling ([2df7e64](https://github.com/Spippolo-82/Sonora/commit/2df7e6405c0664a66a7a23c29d876713994eae9b))
- A downloaded episode plays from its file when started from its podcast ([2df7e64](https://github.com/Spippolo-82/Sonora/commit/2df7e6405c0664a66a7a23c29d876713994eae9b))

### IMPROVED
- Downloaded episodes stay with the podcasts, out of songs, smart playlists and mixes ([2df7e64](https://github.com/Spippolo-82/Sonora/commit/2df7e6405c0664a66a7a23c29d876713994eae9b))
- The star is as large as the heart in the desktop bar and the tray card ([2df7e64](https://github.com/Spippolo-82/Sonora/commit/2df7e6405c0664a66a7a23c29d876713994eae9b))

## 4.3.7

### NEW
- The stars stand beside the heart in the landscape player, the desktop bar and the tray card too ([04ac45e](https://github.com/Spippolo-82/Sonora/commit/04ac45ea2c6ec49d09ad004435f56c174d041331))

### FIXED
- A heart or rating taken away no longer comes back in smart playlists and Favorites ([dc97e79](https://github.com/Spippolo-82/Sonora/commit/dc97e798b2c6e94000fe0f317c31a020a8a3906e))
- Search and similar artists show the heart given to a server's artist in another app ([dc97e79](https://github.com/Spippolo-82/Sonora/commit/dc97e798b2c6e94000fe0f317c31a020a8a3906e))
- Podcast episodes no longer show a heart and stars ([04ac45e](https://github.com/Spippolo-82/Sonora/commit/04ac45ea2c6ec49d09ad004435f56c174d041331))

## 4.3.6

### NEW
- A server's album artists: order by name or rating, favorites and rating filters ([3b78102](https://github.com/Spippolo-82/Sonora/commit/3b78102505868b3ba42e3a79ffbca234164f6b3c))

### FIXED
- A server's artists show the heart given in another app ([3b78102](https://github.com/Spippolo-82/Sonora/commit/3b78102505868b3ba42e3a79ffbca234164f6b3c))

## 4.3.5

### NEW
- The device's library: order songs, albums and artists by rating ([9090997](https://github.com/Spippolo-82/Sonora/commit/9090997e896658c141857a0336552f99e8d9b2a4))
- A server's pages: order songs, albums and artists by rating ([9090997](https://github.com/Spippolo-82/Sonora/commit/9090997e896658c141857a0336552f99e8d9b2a4))

### FIXED
- Artists rated in another app show their stars in the lists, and the rating filter finds them ([355a152](https://github.com/Spippolo-82/Sonora/commit/355a1524f518f4b1c94498563c5a0377b283adfc))

## 4.3.4

### NEW
- The device's library: filter albums, artists and songs by heart and stars ([04beab5](https://github.com/Spippolo-82/Sonora/commit/04beab54fa227efffe4ad8fc37e1cf68417c6942))
- A server's pages: filter by stars, and by heart also on Plex and Jellyfin ([04beab5](https://github.com/Spippolo-82/Sonora/commit/04beab54fa227efffe4ad8fc37e1cf68417c6942))
- By voice: "play my favorite albums" and "play my favorite artists" ([04beab5](https://github.com/Spippolo-82/Sonora/commit/04beab54fa227efffe4ad8fc37e1cf68417c6942))

### FIXED
- Library: the favorites and stars filters also list YouTube songs ([04beab5](https://github.com/Spippolo-82/Sonora/commit/04beab54fa227efffe4ad8fc37e1cf68417c6942))
- The Home of a server without favorites, such as Plex, shows the favorite albums ([04beab5](https://github.com/Spippolo-82/Sonora/commit/04beab54fa227efffe4ad8fc37e1cf68417c6942))
- Home showcase: Play is no longer cut on narrow phones ([04beab5](https://github.com/Spippolo-82/Sonora/commit/04beab54fa227efffe4ad8fc37e1cf68417c6942))

## 4.3.3

### NEW
- Android Auto: Favorite artists, next to Favorite albums ([24ed4ae](https://github.com/Spippolo-82/Sonora/commit/24ed4ae93a9f55f7ab736b16b0505c410b7ee947))
- The favorite artists in the Home of a single server, the favorite albums and artists in the device's ([24ed4ae](https://github.com/Spippolo-82/Sonora/commit/24ed4ae93a9f55f7ab736b16b0505c410b7ee947))
- The heart on the device's albums in the Home showcase ([24ed4ae](https://github.com/Spippolo-82/Sonora/commit/24ed4ae93a9f55f7ab736b16b0505c410b7ee947))

### FIXED
- Library: the favorites and stars filters also list YouTube albums and artists not saved on YouTube ([24ed4ae](https://github.com/Spippolo-82/Sonora/commit/24ed4ae93a9f55f7ab736b16b0505c410b7ee947))
- Home: the favorites shelves appear with only YouTube on ([24ed4ae](https://github.com/Spippolo-82/Sonora/commit/24ed4ae93a9f55f7ab736b16b0505c410b7ee947))
- The heart of the server's recently played albums is shown ([24ed4ae](https://github.com/Spippolo-82/Sonora/commit/24ed4ae93a9f55f7ab736b16b0505c410b7ee947))

### IMPROVED
- Android Auto: Favorite albums is also in Mixes and smart playlists ([24ed4ae](https://github.com/Spippolo-82/Sonora/commit/24ed4ae93a9f55f7ab736b16b0505c410b7ee947))

## 4.3.2

### NEW
- Home: the favorite artists of every source, next to the favorite albums ([69f8c43](https://github.com/Spippolo-82/Sonora/commit/69f8c439ccce3c473f884ec36a470276f8c876d3))
- Hearts and stars on YouTube's albums and artists, on their pages and in the lists ([69f8c43](https://github.com/Spippolo-82/Sonora/commit/69f8c439ccce3c473f884ec36a470276f8c876d3))
- ⋮ menu on the songs and albums of Now Playing's album and artist sheet ([69f8c43](https://github.com/Spippolo-82/Sonora/commit/69f8c439ccce3c473f884ec36a470276f8c876d3))
- Hearts and stars for several downloads at once, from the selection's ⋮ menu ([69f8c43](https://github.com/Spippolo-82/Sonora/commit/69f8c439ccce3c473f884ec36a470276f8c876d3))

### FIXED
- The heart and stars of round artist covers are no longer cut ([69f8c43](https://github.com/Spippolo-82/Sonora/commit/69f8c439ccce3c473f884ec36a470276f8c876d3))

### IMPROVED
- A device album opens in track order, with the numbers in place of the covers ([69f8c43](https://github.com/Spippolo-82/Sonora/commit/69f8c439ccce3c473f884ec36a470276f8c876d3))
- Android Auto: Favorite albums lists the device's and every other source's too ([69f8c43](https://github.com/Spippolo-82/Sonora/commit/69f8c439ccce3c473f884ec36a470276f8c876d3))

## 4.3.1

### NEW
- Long press an album or artist cover for its menu: stars, heart, play, queue, playlist, download ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))
- ⋮ menu on the albums and artists of Search, a server and the device too ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))
- Hearts and stars for several songs at once, from the selection's ⋮ menu ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))
- Hearts and stars in the numbered songs of an album and in Now Playing's album and artist sheet ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))
- Android Auto: ask by voice for your favorites ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))
- Swipe on the videos of YouTube's lists too ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))

### FIXED
- Jellyfin: Favorites lists only the albums and artists with a heart ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))
- Hearts and stars on similar artists too ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))

### IMPROVED
- The favorite swipe says when it takes the heart away ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))
- The heart in the notification and in the car says what it does ([7d58f9d](https://github.com/Spippolo-82/Sonora/commit/7d58f9dacdd95c60a5f9d784eeb5eb873b1deda2))

## 4.3.0

### NEW
- Swipe on songs in the Library, Search, every playlist and Downloads too ([6ea7791](https://github.com/Spippolo-82/Sonora/commit/6ea77910b68d6394f7f4c2a6f80e770d24d47e44))
- The "Add to favorites" swipe works on device songs and YouTube videos ([6ea7791](https://github.com/Spippolo-82/Sonora/commit/6ea77910b68d6394f7f4c2a6f80e770d24d47e44))
- Android Auto: Favorites lists the songs with a heart from every source ([c2312c8](https://github.com/Spippolo-82/Sonora/commit/c2312c81273cc3777de02d057e7449858b79ce82))
- Backup: hearts and stars are saved too, also when you send your accounts to another device ([9650efb](https://github.com/Spippolo-82/Sonora/commit/9650efb506dcc8e56a9b975b0249533df0d7c8b7))

### FIXED
- Hearts and stars stay on a device song after its file is moved or renamed ([9650efb](https://github.com/Spippolo-82/Sonora/commit/9650efb506dcc8e56a9b975b0249533df0d7c8b7))
- Hearts and stars on the covers of the server and device pages too ([6ea7791](https://github.com/Spippolo-82/Sonora/commit/6ea77910b68d6394f7f4c2a6f80e770d24d47e44))
- A long swipe no longer leaves the row open ([6ea7791](https://github.com/Spippolo-82/Sonora/commit/6ea77910b68d6394f7f4c2a6f80e770d24d47e44))

### IMPROVED
- A server's Favorites mix plays its songs with a heart, as on the Home ([c2312c8](https://github.com/Spippolo-82/Sonora/commit/c2312c81273cc3777de02d057e7449858b79ce82))
- Fuller ⋮ menu for songs in Search and in playlists of several sources ([6ea7791](https://github.com/Spippolo-82/Sonora/commit/6ea77910b68d6394f7f4c2a6f80e770d24d47e44))

## 4.2.38

### NEW
- Hearts and stars on the covers of the Home, Search, playlists, Downloads and YouTube too ([89c0448](https://github.com/Spippolo-82/Sonora/commit/89c044850a8a695b9a8904c2b0bd959ea0a0acfd))
- Hearts and stars in the ⋮ menu of every song, wherever it is listed ([89c0448](https://github.com/Spippolo-82/Sonora/commit/89c044850a8a695b9a8904c2b0bd959ea0a0acfd))
- Home: the Favorites mix plays the songs and videos with a heart from every source ([e488341](https://github.com/Spippolo-82/Sonora/commit/e488341af2a1942476451d30bf9e067448b68684))
- Home: the Favorites shelf also shows the albums of the device and of every server ([e488341](https://github.com/Spippolo-82/Sonora/commit/e488341af2a1942476451d30bf9e067448b68684))
- Smart downloads: the songs with a heart are kept offline from any server, Plex too ([e488341](https://github.com/Spippolo-82/Sonora/commit/e488341af2a1942476451d30bf9e067448b68684))

### FIXED
- Plex and Jellyfin: lists of favorites the server does not keep are no longer offered empty ([85f5fde](https://github.com/Spippolo-82/Sonora/commit/85f5fdeee72d8f4b75d995efe85d68ab067fb844))
- The Favorites shortcut of the app icon opens the favorites of every source ([e488341](https://github.com/Spippolo-82/Sonora/commit/e488341af2a1942476451d30bf9e067448b68684))

### IMPROVED
- YouTube albums and playlists are saved with a bookmark: the heart is for favorites only ([99aff17](https://github.com/Spippolo-82/Sonora/commit/99aff17bc9ef1a5d716afec12d953e6c742396b9))
- One red for every heart ([89c0448](https://github.com/Spippolo-82/Sonora/commit/89c044850a8a695b9a8904c2b0bd959ea0a0acfd))

## 4.2.37

### NEW
- Stars: "Remove rating" in the ⋮ menu and under the star bar takes a rating away ([dd613b1](https://github.com/Spippolo-82/Sonora/commit/dd613b14c4db1cfc307f126911c34ec1b2d57acb))

### FIXED
- YouTube cache: what is left of streams no longer stored is cleaned up at start ([88510ac](https://github.com/Spippolo-82/Sonora/commit/88510ac337cde18ab135d3ad64cd5514333f35cb))

## 4.2.36

### NEW
- Library: hearts and stars on the covers of songs, albums, artists and videos ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))
- Library: songs, albums and artists can be sorted by rating ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))
- Videos: a "Rated" list with every video you gave stars to, the highest first ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))
- Albums and artists on the device take a heart and stars ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))

### FIXED
- Plex gets only your stars; the heart stays on the device ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))
- Library: the order sheet's tiles follow their rows when the order changes ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))

### IMPROVED
- Library: "Favorites only" works with every source, and with the stars filter also for artists and videos ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))
- The ⋮ menu of albums and artists has stars and heart at the top, as for songs ([d604ba8](https://github.com/Spippolo-82/Sonora/commit/d604ba87efbaa61fe6bfcee8403326c94ae10305))

## 4.2.35

### FIXED
- Library: the picked tab is always in view ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))
- Large text: an album's length no longer disappears from its details ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))
- Counts: "1 song" and "1 episode", no longer "1 songs" ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))
- Sources and accounts: no more empty "Linked services" title ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))

### IMPROVED
- Search bar: a hint that is easier to read ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))
- Library: artists, playlists and folders on the device show how many albums or songs they hold ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))
- Personalization: the Home blocks open from there ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))
- Screen readers: each source's switch says its name ([6ee6104](https://github.com/Spippolo-82/Sonora/commit/6ee610433239e4ecda1dd7a4aed640cbdae70e34))

## 4.2.34

### FIXED
- Podcasts: a podcast that moved or closed says so, on the phone and in Android Auto, and can be searched again from its page ([21b3c5d](https://github.com/Spippolo-82/Sonora/commit/21b3c5dfe89c9fc544d4131cbb732bc5a4a04b20))

### IMPROVED
- The app log says which version is running ([f1f1e58](https://github.com/Spippolo-82/Sonora/commit/f1f1e585341f48add61370f0ea61bf5dcdc29ec7))

## 4.2.33

### FIXED
- Energy saver: no more short interruption at the start of every song with Android Auto ([2ef1cba](https://github.com/Spippolo-82/Sonora/commit/2ef1cba46f54dd78d49653138d147cc7b758da79))
- Home: leaving the page while YouTube shelves load no longer counts as an error ([0c9446c](https://github.com/Spippolo-82/Sonora/commit/0c9446cf24e1fc8127f3d34988250799626ff198))

### IMPROVED
- Podcasts: the log names the podcast whose feed could not be read ([970ea6a](https://github.com/Spippolo-82/Sonora/commit/970ea6ade62c5d11775a8f66412f3498cb2b4a56))

## 4.2.32

### FIXED
- Energy saver: no more short pause between two songs ([49b090a](https://github.com/Spippolo-82/Sonora/commit/49b090af5b9366145d1174b462af2e21326859f1))

### IMPROVED
- Energy saver: the log says whether it is on and why a song stays on the processor ([49b090a](https://github.com/Spippolo-82/Sonora/commit/49b090af5b9366145d1174b462af2e21326859f1))

## 4.2.31

### NEW
- Sonora engine: Energy saver, the phone's audio chip plays the songs with the screen off; it pauses the equalizer and the crossfades ([e959eab](https://github.com/Spippolo-82/Sonora/commit/e959eab827cbf5e48b550fc23c4e0068537c61a4))

## 4.2.30

### NEW
- Log page: choose what the app log records: full, normal or warnings and errors only ([858ea43](https://github.com/Spippolo-82/Sonora/commit/858ea437691163cdc2d81be579a35aa160330f7f))

### IMPROVED
- Sonora engine: the log says how each song followed the one before ([0636ae7](https://github.com/Spippolo-82/Sonora/commit/0636ae7e3f0508e1677bb01ed9bd2eb2d2c14a80))

## 4.2.29

### NEW
- Sonora engine: hi-res songs keep their 24 bits up to the output, equalizer and effects included ([6824159](https://github.com/Spippolo-82/Sonora/commit/6824159aecc1e8d1d94beca37222f2ef87e79ad9))

### IMPROVED
- Sonora engine: a cleaner equalizer, most of all on the low bands ([6824159](https://github.com/Spippolo-82/Sonora/commit/6824159aecc1e8d1d94beca37222f2ef87e79ad9))

## 4.2.28

### FIXED
- Sonora engine: a damaged or unreadable song gives way to the next one instead of stopping the queue ([ef6b9c0](https://github.com/Spippolo-82/Sonora/commit/ef6b9c0aa56dcf256ab3f0052b9350536dbd943b))

## 4.2.27

### FIXED
- Sonora engine: songs follow each other without a gap, as live and mixed albums need ([52b4236](https://github.com/Spippolo-82/Sonora/commit/52b4236ab90a0899eafdb12edf3ee6dc7f8a5bcb))
- "Stop after this song" ends exactly at the end of the song ([52b4236](https://github.com/Spippolo-82/Sonora/commit/52b4236ab90a0899eafdb12edf3ee6dc7f8a5bcb))

## 4.2.26

### NEW
- Sonora engine: the songs you play from your servers are kept on the phone and start from there the next time, without being downloaded again ([333dfb8](https://github.com/Spippolo-82/Sonora/commit/333dfb8bf61090e70161543b00838694f6013b9d))

### IMPROVED
- Settings, Storage: the limits of the server and YouTube song caches are together at the top; YouTube's was in Playback ([333dfb8](https://github.com/Spippolo-82/Sonora/commit/333dfb8bf61090e70161543b00838694f6013b9d))

## 4.2.25

### IMPROVED
- Sonora engine: the app log says how long a server's song took to start and why, and how long the pause between two songs was (search for "engine-start") ([534435e](https://github.com/Spippolo-82/Sonora/commit/534435e545a25fc485a24a3d622b4a4820e93791))

## 4.2.24

### NEW
- ReplayGain works for the songs on your device too: Sonora reads it from their tags and measures the songs that have none, once each ([a1fd705](https://github.com/Spippolo-82/Sonora/commit/a1fd705f7fbe77af814af29ae5abfa2a7148e9f3))

### IMPROVED
- With ReplayGain on, YouTube downloads play as loud as your other songs ([a1fd705](https://github.com/Spippolo-82/Sonora/commit/a1fd705f7fbe77af814af29ae5abfa2a7148e9f3))

## 4.2.23

### FIXED
- Sonora engine: during a crossfade the song that ends keeps its equalizer, headphone correction and volume ([5c8b502](https://github.com/Spippolo-82/Sonora/commit/5c8b502bd3ccd25ec127e56c4ea594d6d029a84c))
- Sonora engine: crossfades work for songs in WebDAV folders with a password, and for formats the phone can't decode by itself ([5c8b502](https://github.com/Spippolo-82/Sonora/commit/5c8b502bd3ccd25ec127e56c4ea594d6d029a84c))
- Sonora engine: loud songs no longer distort when the parametric equalizer or the crossfeed raises them ([5c8b502](https://github.com/Spippolo-82/Sonora/commit/5c8b502bd3ccd25ec127e56c4ea594d6d029a84c))

### IMPROVED
- Sonora engine: streaming with the screen off keeps the phone and the Wi-Fi awake, so the music is less likely to stop ([5c8b502](https://github.com/Spippolo-82/Sonora/commit/5c8b502bd3ccd25ec127e56c4ea594d6d029a84c))
- The app log says which formats your phone could play on its audio chip to save battery (search for "audio-offload") ([5c8b502](https://github.com/Spippolo-82/Sonora/commit/5c8b502bd3ccd25ec127e56c4ea594d6d029a84c))

## 4.2.22

### NEW
- The Library's songs and albums can be narrowed to the ones with at least the stars you pick, from any source ([7821f26](https://github.com/Spippolo-82/Sonora/commit/7821f26d5e8444555f2c5453609ead6d347cdbbf))

### IMPROVED
- Home and Library by kind of content (music, video, podcasts) and, on Android, the Sonora playback engine are now on by default; Settings › Appearance and Playback bring the old ones back, and a choice you already made stays ([4916383](https://github.com/Spippolo-82/Sonora/commit/49163837912bc3b1ad2d8e90aaa76d657263baf8))
- The Library on a phone has one row of controls instead of three: the source and the order open their sheets, and + holds new playlist, smart playlist, import and the device playlists' backup ([7821f26](https://github.com/Spippolo-82/Sonora/commit/7821f26d5e8444555f2c5453609ead6d347cdbbf))

### FIXED
- The ⋮ of the Library's playlists no longer sits alone on a row of its own ([7821f26](https://github.com/Spippolo-82/Sonora/commit/7821f26d5e8444555f2c5453609ead6d347cdbbf))

## 4.2.21

### IMPROVED
- Ready for new kinds of sources: each one appears by itself in the menu, the Library and Search, with its own album, artist and playlist pages ([25f5a3e](https://github.com/Spippolo-82/Sonora/commit/25f5a3e74f3dd395c0cca58029360353cc560116))
- Playlist import and Now Playing's links to the album and the artist work with new sources too ([3654e37](https://github.com/Spippolo-82/Sonora/commit/3654e37694dc7532fb69fb148833f8773822824a))
- Now Playing opens the album and the artist of a song from any of your servers, not only the one in use ([3654e37](https://github.com/Spippolo-82/Sonora/commit/3654e37694dc7532fb69fb148833f8773822824a))
- Server playlists show each song's cover and album, and the album, artist and playlist pages of your servers have the coloured header on wide screens too ([34e03da](https://github.com/Spippolo-82/Sonora/commit/34e03dae8bdc893d0e7edc46e2a8f8c7644b37ea))

## 4.2.20

### NEW
- Hearts and stars work the same for every song, album and artist: kept on the device, then sent to the source for what it keeps (Navidrome both, YouTube the heart), later if it can't be reached ([b6fc150](https://github.com/Spippolo-82/Sonora/commit/b6fc150239f9345b44a7a3114791b6ca26ffad08))
- Queue: Start radio and Download in the ⋮ menu of songs from your servers too, and Start radio for the ones on the device ([b6fc150](https://github.com/Spippolo-82/Sonora/commit/b6fc150239f9345b44a7a3114791b6ca26ffad08))
- The heart in the notification and the widget appears for every song ([b6fc150](https://github.com/Spippolo-82/Sonora/commit/b6fc150239f9345b44a7a3114791b6ca26ffad08))

### IMPROVED
- Smart playlists, radio, Auto DJ, Quick mixes, Play again and Android Auto treat every source the same way, ready for new ones ([b6fc150](https://github.com/Spippolo-82/Sonora/commit/b6fc150239f9345b44a7a3114791b6ca26ffad08))

## 4.2.19

### NEW
- YouTube history: remove a video from its ⋮ menu ([a8c6fda](https://github.com/Spippolo-82/Sonora/commit/a8c6fda8f32f0603879b05be9c4feabc71799e4d))

### FIXED
- YouTube: a video removed from a list no longer comes back while the next page loads ([a8c6fda](https://github.com/Spippolo-82/Sonora/commit/a8c6fda8f32f0603879b05be9c4feabc71799e4d))

## 4.2.18

### NEW
- Library: import playlists from Spotify, Apple Music and other services from a file (ZIP, CSV, M3U, JSON); each song is looked for in your sources, and the ones not found stay in the playlist grayed out ([d5635ff](https://github.com/Spippolo-82/Sonora/commit/d5635ff9ce9f97af259175ac2af08d15e651b4f0))

### IMPROVED
- Edit tags: details and cover are searched online separately, with a choice of which details to use and a grid of covers to pick from ([5101781](https://github.com/Spippolo-82/Sonora/commit/51017811c91d27c854b9d3e139c62f5eb0fb46da))

## 4.2.17

### NEW
- Android Auto: every tab has its icon, with your server's own logo ([a193c26](https://github.com/Spippolo-82/Sonora/commit/a193c2628966928148c269a302aaffd0b58495ab))

### FIXED
- YouTube: resuming a video with a skipped part at the start began from the beginning ([4aebc61](https://github.com/Spippolo-82/Sonora/commit/4aebc61dd988cf1068b63274b5737d92302a2445))
- Start radio on the song playing now no longer restarts it ([4aebc61](https://github.com/Spippolo-82/Sonora/commit/4aebc61dd988cf1068b63274b5737d92302a2445))
- YouTube Home: the "Custom feed" chip, which opened an empty page, is gone ([4aebc61](https://github.com/Spippolo-82/Sonora/commit/4aebc61dd988cf1068b63274b5737d92302a2445))
- YouTube: a possible freeze on 32-bit phones with a damaged video, and a rare crash when the track changes with the audio-only view open ([601a915](https://github.com/Spippolo-82/Sonora/commit/601a9151bd54cdef1cee451e529b21a561bdcaa2))

### IMPROVED
- The shelves by ListenBrainz and Libre.fm's account show their logos, and Play again's source filter has the same icon chips as Search ([a193c26](https://github.com/Spippolo-82/Sonora/commit/a193c2628966928148c269a302aaffd0b58495ab))

## 4.2.16

### IMPROVED
- Internal cleanup: unused code, strings and dependencies removed, with nothing changed in how the app works ([3f8f7ac](https://github.com/Spippolo-82/Sonora/commit/3f8f7ac3f1aa55e2889cde23a1fe0699b2088e4b))

## 4.2.15

### NEW
- YouTube Music is a source of its own beside YouTube: its switch, page, Home shelves, Library and Search filter, one account for both ([528b12c](https://github.com/Spippolo-82/Sonora/commit/528b12c6b8b1bef639006bbd2f79fc05fac06e26))
- Desktop: updates itself from Sonora's releases on Windows (installed), and on Linux from the .deb or the AppImage ([9989cd8](https://github.com/Spippolo-82/Sonora/commit/9989cd8932a00b5fa0b9a4afec2150db530af592))

### IMPROVED
- New layout: the Video Home shows the channels you follow and their latest videos, then large previews in YouTube's own order ([3e7b15a](https://github.com/Spippolo-82/Sonora/commit/3e7b15a778363449e29be912e8c1f1b6ca674f91))

## 4.2.14

### IMPROVED
- Desktop: Now Playing laid out for a wide window, in the cover's colors, with the queue or the lyrics at the side ([5fd3229](https://github.com/Spippolo-82/Sonora/commit/5fd3229de976896ce469e0b86de2cbccb81f090c))
- Desktop: the player bar is a card in the cover's colors, with a larger cover and play button ([5fd3229](https://github.com/Spippolo-82/Sonora/commit/5fd3229de976896ce469e0b86de2cbccb81f090c))
- Desktop: the tray's player shows the heart and the next song ([5fd3229](https://github.com/Spippolo-82/Sonora/commit/5fd3229de976896ce469e0b86de2cbccb81f090c))
- Desktop: the showcase lists its next items beside the one shown ([eb34dd3](https://github.com/Spippolo-82/Sonora/commit/eb34dd3466b4335e2f5f2b979a38d29c89667a72))
- Desktop, new layout: Music, Video, Podcasts sit in the top bar, the search field at its end ([eb34dd3](https://github.com/Spippolo-82/Sonora/commit/eb34dd3466b4335e2f5f2b979a38d29c89667a72))
- Desktop, new layout: playlists and favorites sit side by side on Home ([f081e0b](https://github.com/Spippolo-82/Sonora/commit/f081e0b47d2e3f6224c54fa0590df9f47edd1efb))
- Desktop: Library lists keep a readable width and show each item's source ([eb34dd3](https://github.com/Spippolo-82/Sonora/commit/eb34dd3466b4335e2f5f2b979a38d29c89667a72))
- Desktop: the device source is called This PC ([eb34dd3](https://github.com/Spippolo-82/Sonora/commit/eb34dd3466b4335e2f5f2b979a38d29c89667a72))

## 4.2.13

### FIXED
- New layout: the Video Home no longer shows YouTube's music pages nor breaks the page's color ([9584636](https://github.com/Spippolo-82/Sonora/commit/958463631e911ba38cba7293fb97cc400dd13f8c))
- YouTube: a showcase video no longer names its author twice ([9584636](https://github.com/Spippolo-82/Sonora/commit/958463631e911ba38cba7293fb97cc400dd13f8c))

### IMPROVED
- New layout: YouTube Music is a source of the Music Home ([9584636](https://github.com/Spippolo-82/Sonora/commit/958463631e911ba38cba7293fb97cc400dd13f8c))
- The search field and the Music, Video, Podcasts buttons take the page's color ([9584636](https://github.com/Spippolo-82/Sonora/commit/958463631e911ba38cba7293fb97cc400dd13f8c))

## 4.2.12

### NEW
- Library: the videos on the device have a list of their own ([708e474](https://github.com/Spippolo-82/Sonora/commit/708e474d80596043a3ad40f332df6bdf0c794fca))
- Library: the device's Recently played, Top tracks, Rediscover and Random mix among the playlists ([56e8861](https://github.com/Spippolo-82/Sonora/commit/56e8861e69050557003677c8be846f390cb1ddfb))
- Library: import, back up and restore playlists from the Playlists list ([56e8861](https://github.com/Spippolo-82/Sonora/commit/56e8861e69050557003677c8be846f390cb1ddfb))
- Library: All artists of a server, beside its album artists ([56e8861](https://github.com/Spippolo-82/Sonora/commit/56e8861e69050557003677c8be846f390cb1ddfb))
- Library: download every server song of a list in one tap ([56e8861](https://github.com/Spippolo-82/Sonora/commit/56e8861e69050557003677c8be846f390cb1ddfb))
- Library: select several songs in the grid too ([56e8861](https://github.com/Spippolo-82/Sonora/commit/56e8861e69050557003677c8be846f390cb1ddfb))

### FIXED
- New layout: the icon's Shuffle library and Favorites open the Library on Music ([708e474](https://github.com/Spippolo-82/Sonora/commit/708e474d80596043a3ad40f332df6bdf0c794fca))

## 4.2.11

### FIXED
- New layout: the Home's color reaches the top, with no pale band under the bar ([a18d98e](https://github.com/Spippolo-82/Sonora/commit/a18d98eb8211e85685f5ece6d768f9dea686feca))

## 4.2.10

### NEW
- Library: hold a song to pick several, then add them to a playlist, download or queue them ([ced677c](https://github.com/Spippolo-82/Sonora/commit/ced677c2883ba6d4db3ee03624262c730d9ef115))
- Library: Watch later and your playlists among YouTube's lists ([ced677c](https://github.com/Spippolo-82/Sonora/commit/ced677c2883ba6d4db3ee03624262c730d9ef115))

### IMPROVED
- Library: a server's song has its full menu (queue, radio, playlist, album, artist, download) ([ced677c](https://github.com/Spippolo-82/Sonora/commit/ced677c2883ba6d4db3ee03624262c730d9ef115))

## 4.2.9

### NEW
- Library: sort albums and songs by recently added, year or most played ([44c9723](https://github.com/Spippolo-82/Sonora/commit/44c97237ea0e7cc45d20c321e9840ec0642100f9))
- Library: filter the list by name on a phone ([44c9723](https://github.com/Spippolo-82/Sonora/commit/44c97237ea0e7cc45d20c321e9840ec0642100f9))
- Home: a Favorites shelf and the device's most played ([44c9723](https://github.com/Spippolo-82/Sonora/commit/44c97237ea0e7cc45d20c321e9840ec0642100f9))
- Settings, Appearance: a new layout to try, Home and Library by kind of content (music, video, podcasts) ([9890228](https://github.com/Spippolo-82/Sonora/commit/9890228b667d0798e5bd84ed5140c03556093ba5))

### FIXED
- Back from an album opened on the Home or the Library returns there in one step ([44c9723](https://github.com/Spippolo-82/Sonora/commit/44c97237ea0e7cc45d20c321e9840ec0642100f9))
- Home: See all opens the Library on that shelf's list ([44c9723](https://github.com/Spippolo-82/Sonora/commit/44c97237ea0e7cc45d20c321e9840ec0642100f9))
- Lyrics: the karaoke color no longer steps back now and then ([88b9175](https://github.com/Spippolo-82/Sonora/commit/88b9175aad9b2bd4805526b1535e21bdc8de4a8d))

### IMPROVED
- Library: the favorites heart and Genres work with every source shown; the tab and the grid or list are remembered ([44c9723](https://github.com/Spippolo-82/Sonora/commit/44c97237ea0e7cc45d20c321e9840ec0642100f9))

## 4.2.8

### NEW
- Sonora engine: crossfeed for headphones, in the equalizer, light, medium or strong ([fd23cd0](https://github.com/Spippolo-82/Sonora/commit/fd23cd002d11b448162c24ee005f06ca5d452d13))
- Android: hold the app's icon for four shortcuts: Resume, Shuffle library, Favorites, Search ([d241a5d](https://github.com/Spippolo-82/Sonora/commit/d241a5d9aa91cb8140e0d075b6f0ea96b3b9bb95))
- Auto DJ also continues a queue of YouTube videos, with the playing video's radio ([313186a](https://github.com/Spippolo-82/Sonora/commit/313186abf8e912a00772e7a9d2b733bc9f84ccc8))

### FIXED
- A YouTube video no longer stays alone in its queue when its radio fails to load: Sonora asks for it again ([313186a](https://github.com/Spippolo-82/Sonora/commit/313186abf8e912a00772e7a9d2b733bc9f84ccc8))

## 4.2.7

### NEW
- Sonora engine: a parametric equalizer, with a curve you can drag, beside the ten bands ([1e82702](https://github.com/Spippolo-82/Sonora/commit/1e827029644d65de4b26d4e1ab4be3f955a96a87))
- Sonora engine: find your headphones and fill the equalizer with their measured correction, from AutoEq ([1e82702](https://github.com/Spippolo-82/Sonora/commit/1e827029644d65de4b26d4e1ab4be3f955a96a87))
- Sonora engine: each output (headphones, speaker, car) can keep its own equalizer ([1e82702](https://github.com/Spippolo-82/Sonora/commit/1e827029644d65de4b26d4e1ab4be3f955a96a87))
- Sonora engine: skip the silence between songs when no crossfade is on, with a switch in Settings, Playback ([b959603](https://github.com/Spippolo-82/Sonora/commit/b9596032a335a6124cb79ceae7643b62e3ec1b57))

### IMPROVED
- Sonora engine: smart fades know the next song when shuffling too ([b959603](https://github.com/Spippolo-82/Sonora/commit/b9596032a335a6124cb79ceae7643b62e3ec1b57))

## 4.2.6

### NEW
- The Bars seek bar shows each song's real levels; streamed songs too with a switch in Settings, and on Wi-Fi only if you want ([abccc9d](https://github.com/Spippolo-82/Sonora/commit/abccc9d98283a955330303ec5bcf30df231787c5))
- Android: a second playback engine, Sonora (beta), to choose in Settings, Playback; YMusic stays the default ([ef67c42](https://github.com/Spippolo-82/Sonora/commit/ef67c4207d744b0f8035d3a26ded625465eab4d6))
- Smart fades with the Sonora engine: a crossfade follows the songs' sound and skips the silence at their ends ([0be3424](https://github.com/Spippolo-82/Sonora/commit/0be3424ec42f8582ece3c02d8b9ae8f865f813b7))

## 4.2.5

### NEW
- Sonos speakers show up as rooms and groups: cast to a group, add or remove a room and set each room's volume ([4e169d9](https://github.com/Spippolo-82/Sonora/commit/4e169d925702610a4841086be92b05ee420790aa))
- Songs follow each other without a pause on DLNA devices that allow it ([37c2ed6](https://github.com/Spippolo-82/Sonora/commit/37c2ed6ce2977e1b82d7a7f1b458d401beb12e08))
- Casting to a DLNA device stops when another app or a remote changes its music, with a switch in Settings, Playback ([f423b74](https://github.com/Spippolo-82/Sonora/commit/f423b74d93056761f18e1c18f2a9348b1fd0e9e2))

## 4.2.3

### NEW
- Settings can be searched: the search in Settings finds the rows of every page, of the sources and of each server's form, flips a switch in place and opens anything else with the row pointed out ([e18ff10](https://github.com/Spippolo-82/Sonora/commit/e18ff10da09ee8594ff9984d5e7f41c60a6498fe))
- A quick tour of five pages on the first launch, to skip or to see again from Settings, About and updates ([37653dc](https://github.com/Spippolo-82/Sonora/commit/37653dc8cc511b9a258fcf57f2e29f562d2ff0dc))

## 4.2.2

### NEW
- A download waiting for another try says when ("Retrying in 5 min"), and the Downloads page has a notice with "Retry" for all of them ([7ba44d7](https://github.com/Spippolo-82/Sonora/commit/7ba44d7eb8def1b67b47b4cc5ca4a006c8998483))
- Connect: a device nearby whose Sonora is too old to pair shows "Update needed", and one that tries to pair is named in a message ([127591a](https://github.com/Spippolo-82/Sonora/commit/127591a9aa96d1149707bfdf6ee375e84fddf3af), [d8cb8ff](https://github.com/Spippolo-82/Sonora/commit/d8cb8ffcb8685075c35d6caa77082dd9a1112b24))

### IMPROVED
- The Devices page is redrawn: linked devices with what they play and the "Listen there" and "Listen here" buttons, the devices on this Wi-Fi with a Link button each, and the settings in one group ([d8cb8ff](https://github.com/Spippolo-82/Sonora/commit/d8cb8ffcb8685075c35d6caa77082dd9a1112b24), [ed2ba28](https://github.com/Spippolo-82/Sonora/commit/ed2ba288c9cabd9ec2b381edd6e6cdf54917f193))
- Connect: devices show the icon of what they are (phone, tablet, computer, TV), once they run this version ([127591a](https://github.com/Spippolo-82/Sonora/commit/127591a9aa96d1149707bfdf6ee375e84fddf3af))
- A download that stopped for lack of network says "No connection" ([7ba44d7](https://github.com/Spippolo-82/Sonora/commit/7ba44d7eb8def1b67b47b4cc5ca4a006c8998483))

## 4.2.1

### NEW
- A server with a self-signed or private certificate can be trusted from its sign-in form, after comparing its fingerprint; the trust holds for that server alone ([0a1e42d](https://github.com/Spippolo-82/Sonora/commit/0a1e42d82b011735a0d47735a4c9c457f8c1c211))
- Editing a server shows a Security group: the certificate and who issued it, "Accept only this certificate", and "Send the password to the server" for LDAP accounts ([0a1e42d](https://github.com/Spippolo-82/Sonora/commit/0a1e42d82b011735a0d47735a4c9c457f8c1c211))
- Downloads can wait for Wi-Fi: a switch in Settings, Downloads; the Downloads page says how many are waiting and has "Download now" ([cce60f9](https://github.com/Spippolo-82/Sonora/commit/cce60f936c5b3b630ee68b01361aa26e03fa91a3))
- The app log can be read in the app, with filters and a search, from Settings, About and from "Report a problem" ([a38e0f6](https://github.com/Spippolo-82/Sonora/commit/a38e0f6948bb52ffe5ae3723d1a16e2254a1666a))
- A download cut off by closing the app starts again when the app comes back, and one that failed on the network is tried again by itself, at growing intervals ([7b6518d](https://github.com/Spippolo-82/Sonora/commit/7b6518d35d08ee31fe4663e93aa4cfdd9db3bfbe))

### IMPROVED
- A server on a public address over plain http asks before connecting, and offers https first ([0a1e42d](https://github.com/Spippolo-82/Sonora/commit/0a1e42d82b011735a0d47735a4c9c457f8c1c211))
- A Subsonic server that refuses the one-time code asks before the password is sent with every request ([0a1e42d](https://github.com/Spippolo-82/Sonora/commit/0a1e42d82b011735a0d47735a4c9c457f8c1c211))
- A server whose certificate changed says so on its page, with the old and the new fingerprint to compare ([7756fe3](https://github.com/Spippolo-82/Sonora/commit/7756fe3a6f39a1b3c193b62df054e7f88e24eb4f))
- In Italian, dates are written day first with Italian month names ([2d590f0](https://github.com/Spippolo-82/Sonora/commit/2d590f065d12949223939bad95505b37ea296992))
- A server song's download goes on from the bytes it already has ([4b07078](https://github.com/Spippolo-82/Sonora/commit/4b0707844edce652d641eeea15f40360fdb64395))
- The device library opens faster on large collections: its list is read once between changes ([7760f2b](https://github.com/Spippolo-82/Sonora/commit/7760f2b5727387966b344508e36be752d741e932))
- On Android the download queue and the play history write faster and block readers less ([8189daa](https://github.com/Spippolo-82/Sonora/commit/8189daa24a4e5c789c07b3fea75606bfe9b4863e))
- With several servers, a song counts as downloaded only on the server it came from ([21bfb1a](https://github.com/Spippolo-82/Sonora/commit/21bfb1a5bcf338a0e92a6f5d746598a1809564a7))
- Screens of the same server share one connection, and changing one server no longer reloads the others ([227bf3a](https://github.com/Spippolo-82/Sonora/commit/227bf3a31d599157717a3e670565b011e2ab6562))
- Moving or hiding a block of Home no longer reloads the blocks after it ([7b8332e](https://github.com/Spippolo-82/Sonora/commit/7b8332e77ed4373844144c259e68c505b84d41df))
- Connect: the emoji shown when pairing can no longer be steered by a device in between. Pairing a new device needs this version on both; devices already paired keep working ([ca79226](https://github.com/Spippolo-82/Sonora/commit/ca7922644a6a5b96f3ea8eaa0c5bd4d8c082ea70))
- Connect: a QR code for pairing works for five minutes, then the screen shows a new one ([ca79226](https://github.com/Spippolo-82/Sonora/commit/ca7922644a6a5b96f3ea8eaa0c5bd4d8c082ea70))
- Connect: a paired device is found on the network only through its own, proven announcements ([0c33bf5](https://github.com/Spippolo-82/Sonora/commit/0c33bf527c4be741269a29471c2377bfdd4d6752))
- Cast: a server's songs and covers reach the cast device through this one, so the account's token never leaves it ([3fd9d9e](https://github.com/Spippolo-82/Sonora/commit/3fd9d9e21e75ac3df549926d6c3efb5f56407bc7))
- Cast: music in a WebDAV folder can be cast ([6804930](https://github.com/Spippolo-82/Sonora/commit/680493072adc04d19a314691b7af8ac80d77a5a7))
- Cast on Android: the phone keeps casting with the screen off or the app in the background, and a silent notification names the device and can stop it ([bde80fc](https://github.com/Spippolo-82/Sonora/commit/bde80fc7564c713077be163537d9cdaf0ab4b7d5))

## 4.2.0

### NEW
- On Android, server passwords, scrobbling sessions and Connect pairing keys are kept encrypted with a key that never leaves the device; after a backup is restored on another device they are asked for again ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))

### FIXED
- Cast, the podcast resume and SponsorBlock steer the player safely from the background ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Two podcast changes saved at the same moment are both kept, and so are a heart and a rating set together ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- A tag edit that fails while writing puts the song back as it was ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Cancelling a download while it converts stops the conversion ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- A pairing whose connection drops reports it ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- A malformed answer on the network no longer ends the search for Cast devices ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Search and Home no longer wait without end for a source that does not answer ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- "Stay reachable" stops quietly when Android refuses to start it in the background ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))

### IMPROVED
- What other apps can read of the song playing no longer carries a server's address or credentials, and only trusted controllers can change favorites or Auto DJ ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- A Subsonic server that needs the password itself gets it only over https or on the local network ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Updates are downloaded only from Sonora's own release files ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Connect takes at most eight links from the network at once, drops a slow or oversized first message, and answers a recorded request only once ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Cast reads a renderer's description only from the local network, and its file server serves a bounded number of clients ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- The YouTube scripts read only the settings they use ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Android backups leave out the app log, a downloaded update and the artwork key ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- The app log is written in batches, lighter on storage and battery ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Wi-Fi stays at full power while a server's stream plays with the screen off ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- The Library builds its rows off the main thread, long queues cost less while playing, and the theme's color blend is lighter ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- Lyrics are searched once per song ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))
- A server song's download reports its progress a few times a second ([579b21e](https://github.com/Spippolo-82/Sonora/commit/579b21e321bf50f54f68f58d7df5a17bf4d3838c))

## 4.1.9

### NEW
- Albums, artists and playlists in the Library have a menu, on ⋮ and on a right click: Play, Shuffle, Queue next, Queue last and Add to playlist ([162ebe4](https://github.com/Spippolo-82/Sonora/commit/162ebe40a7afd37671b0fbac3e0b89d9de1a887e))
- On a server the menu also has Download, Share, Add to or Remove from favorites for albums and artists, Start radio for an artist, and Rename and Delete for a playlist ([162ebe4](https://github.com/Spippolo-82/Sonora/commit/162ebe40a7afd37671b0fbac3e0b89d9de1a887e))
- The app's own playlists can be renamed and deleted from their menu in the Library, and a smart playlist played from it ([162ebe4](https://github.com/Spippolo-82/Sonora/commit/162ebe40a7afd37671b0fbac3e0b89d9de1a887e))
- A YouTube playlist or album plays whole from its menu, a channel plays its page of videos, and videos in History and Liked have the full video menu ([162ebe4](https://github.com/Spippolo-82/Sonora/commit/162ebe40a7afd37671b0fbac3e0b89d9de1a887e))
- With podcasts picked, the Library lists the downloaded episodes ([162ebe4](https://github.com/Spippolo-82/Sonora/commit/162ebe40a7afd37671b0fbac3e0b89d9de1a887e))
- A YouTube playlist or album has Download in its Library menu, which opens the download page with the format choice ([162ebe4](https://github.com/Spippolo-82/Sonora/commit/162ebe40a7afd37671b0fbac3e0b89d9de1a887e))

### IMPROVED
- In a wide window the Library's list is laid out in columns under a header: Title, Artist, Album and Duration for songs ([162ebe4](https://github.com/Spippolo-82/Sonora/commit/162ebe40a7afd37671b0fbac3e0b89d9de1a887e))

## 4.1.8

### IMPROVED
- The Library counts what it lists by its name (albums, songs, artists…) instead of "items" ([b3289a4](https://github.com/Spippolo-82/Sonora/commit/b3289a4e9d1311afe15a479b89dd57c8449c935a))
- With the device picked, the Library has a Scan button, and its lists follow a scan as it ends ([b3289a4](https://github.com/Spippolo-82/Sonora/commit/b3289a4e9d1311afe15a479b89dd57c8449c935a))
- YouTube's playlists, albums, artists, history, liked videos and subscriptions list every page, not only the first ([b3289a4](https://github.com/Spippolo-82/Sonora/commit/b3289a4e9d1311afe15a479b89dd57c8449c935a))
- Songs shown as a grid in the Library have their menu too, also on a right click ([b3289a4](https://github.com/Spippolo-82/Sonora/commit/b3289a4e9d1311afe15a479b89dd57c8449c935a))
- In a wide window the Library's Filter is a pill with a search icon and a clear button, and a right click opens the menu where the pointer is ([b3289a4](https://github.com/Spippolo-82/Sonora/commit/b3289a4e9d1311afe15a479b89dd57c8449c935a))

## 4.1.7

### FIXED
- The covers in Play again, and of a queue started from it, show away from home for music listened to on a server's local address ([b40a1f2](https://github.com/Spippolo-82/Sonora/commit/b40a1f2ff1f9293d65647a9e9edc25d01626a071))
- A queue from a server keeps playing, also from the mini player, after the server moves between its home and main address ([b40a1f2](https://github.com/Spippolo-82/Sonora/commit/b40a1f2ff1f9293d65647a9e9edc25d01626a071))

## 4.1.6

### FIXED
- A queue in Play again listened to at home on a server's local address starts again away from home ([a793a15](https://github.com/Spippolo-82/Sonora/commit/a793a15c5a2f7d478be5589b572a149673eef0a5))
- Play again, mixed and smart playlists say so when the server cannot be reached, instead of staying silent ([a793a15](https://github.com/Spippolo-82/Sonora/commit/a793a15c5a2f7d478be5589b572a149673eef0a5))

## 4.1.5

### IMPROVED
- One Library for every source: the sources sit in a row at the top, "All" first, and picking one filters the same page instead of opening a different screen ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))
- Picking a source in the menu while in the Library filters it too, and Back from a source's own page returns to the Library ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))
- Sort, direction and grid or list share one row with the item count, above the list instead of under it ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))
- Every song in the Library has its menu, the one playing is highlighted, and Songs gets Play and Shuffle ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))
- With one source picked, the Library adds that source's own lists: genres and folders on the device; genres, recently played and a favorites-only heart on a server; history, liked videos and subscriptions on YouTube; latest and unfinished episodes for podcasts ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))
- In a wide window the Library's grid uses larger covers, a Filter field narrows the list by name, a right click on a song opens its menu and a scrollbar shows where you are ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))
- The desktop window opens at 1280×800 the first time, wide enough for the side rail ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))

### FIXED
- Tapping a song in the Library plays the list as shown, in its order, instead of that song's whole source ([b09c8ad](https://github.com/Spippolo-82/Sonora/commit/b09c8ad682b6a4b1d9bcee378e7bfdf8628024d3))

## 4.1.4

### FIXED
- The desktop app builds again, so the release ships its Windows and Linux installers ([199603e](https://github.com/Spippolo-82/Sonora/commit/199603e5c9dd0146a617127719980ce6922f4e0c))

## 4.1.3

### IMPROVED
- Going back to Home or Library no longer reloads everything: pages keep what they loaded in the last 20 minutes ([c8b8715](https://github.com/Spippolo-82/Sonora/commit/c8b87157adeb5e0618f9166486e6a32ae20f6d46))
- The Home's showcase keeps the card you are looking at instead of switching on its own ([c8b8715](https://github.com/Spippolo-82/Sonora/commit/c8b87157adeb5e0618f9166486e6a32ae20f6d46))
- The Library comes back as you left it, with its tab, filters and scroll position ([c8b8715](https://github.com/Spippolo-82/Sonora/commit/c8b87157adeb5e0618f9166486e6a32ae20f6d46))
- Back from a source opened in the menu returns to the Home or Library you came from ([c8b8715](https://github.com/Spippolo-82/Sonora/commit/c8b87157adeb5e0618f9166486e6a32ae20f6d46))
- Smoother scrolling and lighter memory use for covers in lists, Now Playing and the mini player ([15fa041](https://github.com/Spippolo-82/Sonora/commit/15fa041855009ff27123b8e1a5794eb76a5ca291))

### FIXED
- "Couldn't refresh, showing saved content" no longer flashes when only one source briefly fails ([c8b8715](https://github.com/Spippolo-82/Sonora/commit/c8b87157adeb5e0618f9166486e6a32ae20f6d46))
- The Library's source filters list only the sources that have the open tab, so no empty "Nothing here yet" ([c8b8715](https://github.com/Spippolo-82/Sonora/commit/c8b87157adeb5e0618f9166486e6a32ae20f6d46))
- Apostrophes show correctly in the Add podcast sheet and a few other texts ([c8b8715](https://github.com/Spippolo-82/Sonora/commit/c8b87157adeb5e0618f9166486e6a32ae20f6d46))
- The mini player's picture no longer jumps in size when it appears ([15fa041](https://github.com/Spippolo-82/Sonora/commit/15fa041855009ff27123b8e1a5794eb76a5ca291))

## 4.1.1

### NEW
- Now Playing shows the stream's codec, sample rate, bit depth, 5.1/7.1 channels and Spatial Audio ([1566b5e](https://github.com/Spippolo-82/Sonora/commit/1566b5e65ccc5448a04d9ee87014147abba57536))

### IMPROVED
- One Settings entry arranges the menu of songs and videos; the video-only actions are marked ([1566b5e](https://github.com/Spippolo-82/Sonora/commit/1566b5e65ccc5448a04d9ee87014147abba57536))
- A round search button replaces the search field when a long title leaves it no room ([1566b5e](https://github.com/Spippolo-82/Sonora/commit/1566b5e65ccc5448a04d9ee87014147abba57536))
- The equalizer's header carries its icon, and its controls dim more clearly under the system's effects ([1566b5e](https://github.com/Spippolo-82/Sonora/commit/1566b5e65ccc5448a04d9ee87014147abba57536))
- No sleep-timer shortcut in Now Playing's top bar; it stays among the action buttons ([1566b5e](https://github.com/Spippolo-82/Sonora/commit/1566b5e65ccc5448a04d9ee87014147abba57536))

### FIXED
- The last row of Devices scrolls clear of the mini player ([1566b5e](https://github.com/Spippolo-82/Sonora/commit/1566b5e65ccc5448a04d9ee87014147abba57536))
- The listening overview's two buttons have the same size ([1566b5e](https://github.com/Spippolo-82/Sonora/commit/1566b5e65ccc5448a04d9ee87014147abba57536))

## 4.1.0

### IMPROVED
- Now Playing's ⋯ menu shows four quick actions, then the rest as rows; quality and audio track open inside it ([e601925](https://github.com/Spippolo-82/Sonora/commit/e6019258f1647b8a3b45f6f0143da7b3a6746109))
- The queue opens in a sheet with Clear and Save ([e601925](https://github.com/Spippolo-82/Sonora/commit/e6019258f1647b8a3b45f6f0143da7b3a6746109))
- Every sheet, sort control, text field and loading indicator follows the same Material 3 Expressive style ([e601925](https://github.com/Spippolo-82/Sonora/commit/e6019258f1647b8a3b45f6f0143da7b3a6746109))
- The merged library sorts like the other lists, and remembers its order ([e601925](https://github.com/Spippolo-82/Sonora/commit/e6019258f1647b8a3b45f6f0143da7b3a6746109))
- Larger touch targets for icon buttons and the library toolbars ([e601925](https://github.com/Spippolo-82/Sonora/commit/e6019258f1647b8a3b45f6f0143da7b3a6746109))
- Now Playing stays smoother while a song plays ([e601925](https://github.com/Spippolo-82/Sonora/commit/e6019258f1647b8a3b45f6f0143da7b3a6746109))

### FIXED
- Scrobbling and Connect show errors in the error color ([e601925](https://github.com/Spippolo-82/Sonora/commit/e6019258f1647b8a3b45f6f0143da7b3a6746109))

## 4.0.7

### NEW
- A welcome on the Home when nothing fills it yet: add a server, pick a folder or open the sources ([eff5626](https://github.com/Spippolo-82/Sonora/commit/eff5626a98522bd5e6b458eca0e4d8fe11a218a5))
- Sources warns when a server's home Wi-Fi can't be recognized, with Use current subnet and Grant permission ([eff5626](https://github.com/Spippolo-82/Sonora/commit/eff5626a98522bd5e6b458eca0e4d8fe11a218a5))

### IMPROVED
- Server pages that fail to load say why: no connection, an invalid certificate or wrong credentials (with Edit account), or an error code ([eff5626](https://github.com/Spippolo-82/Sonora/commit/eff5626a98522bd5e6b458eca0e4d8fe11a218a5))
- Signing in to a server tells an invalid certificate apart from a network error ([eff5626](https://github.com/Spippolo-82/Sonora/commit/eff5626a98522bd5e6b458eca0e4d8fe11a218a5))

### FIXED
- Android Auto shows a message instead of failing silently when a list or the Home can't load ([eff5626](https://github.com/Spippolo-82/Sonora/commit/eff5626a98522bd5e6b458eca0e4d8fe11a218a5))

## 4.0.5

### NEW
- Server songs get the full song menu: play, queue, radio, playlists, go to album or artist, download and share ([4059185](https://github.com/Spippolo-82/Sonora/commit/40591859b977d072495f255894264610beaa7bf4))
- Podcast episodes have a ⋮ menu: add to queue, add to playlist, download, share, mark as played ([4059185](https://github.com/Spippolo-82/Sonora/commit/40591859b977d072495f255894264610beaa7bf4))
- Download the playing server song from Now Playing ([4059185](https://github.com/Spippolo-82/Sonora/commit/40591859b977d072495f255894264610beaa7bf4))
- Undo after removing a song from a server playlist ([4059185](https://github.com/Spippolo-82/Sonora/commit/40591859b977d072495f255894264610beaa7bf4))

### IMPROVED
- Edit tags and Share are in the queue's, Now Playing's and search results' menus ([4059185](https://github.com/Spippolo-82/Sonora/commit/40591859b977d072495f255894264610beaa7bf4))
- The podcast page has the same header as album pages, with Play, Shuffle and Subscribe ([4059185](https://github.com/Spippolo-82/Sonora/commit/40591859b977d072495f255894264610beaa7bf4))
- The favorite swipe on a server song now also removes it from favorites ([4059185](https://github.com/Spippolo-82/Sonora/commit/40591859b977d072495f255894264610beaa7bf4))

## 4.0.3

### NEW
- One "Add to playlist" for every song: recent playlists, Sonora's own and the song's source's, with Undo ([b30beaf](https://github.com/Spippolo-82/Sonora/commit/b30beaf79b687a2f56e8ab1e98a238a23fbd76ec))
- "Add to <playlist>" adds a song to the last playlist used in one tap, also with a long press in Now Playing ([b30beaf](https://github.com/Spippolo-82/Sonora/commit/b30beaf79b687a2f56e8ab1e98a238a23fbd76ec))
- New playlist asks where to keep it: Sonora (songs from any source), the device, a server or YouTube ([b30beaf](https://github.com/Spippolo-82/Sonora/commit/b30beaf79b687a2f56e8ab1e98a238a23fbd76ec))
- Choose for each Now Playing button whether it sits in the row or in the ⋯ menu ([b30beaf](https://github.com/Spippolo-82/Sonora/commit/b30beaf79b687a2f56e8ab1e98a238a23fbd76ec))

### IMPROVED
- Now Playing's extra actions open from ⋯ in the bottom row, and the device button is an icon ([b30beaf](https://github.com/Spippolo-82/Sonora/commit/b30beaf79b687a2f56e8ab1e98a238a23fbd76ec))
- Mixed playlists are now Sonora playlists, made from the one New playlist ([b30beaf](https://github.com/Spippolo-82/Sonora/commit/b30beaf79b687a2f56e8ab1e98a238a23fbd76ec))

## 4.0.2

### NEW
- Add a podcast by its feed address, and import or export OPML, from one + sheet ([7c71f9e](https://github.com/Spippolo-82/Sonora/commit/7c71f9e3a029b768666bc783bc0a5221ff4dad39))
- Material You is the default theme ([b3c4185](https://github.com/Spippolo-82/Sonora/commit/b3c4185073508f1b2f5286078413442e948f110d))

### IMPROVED
- The Podcast and YouTube pages' colors reach up behind the top bar, as on Home ([a5f65b8](https://github.com/Spippolo-82/Sonora/commit/a5f65b811809293c4b8e20bcad7c2a27ca3210e6))
- The Library's source filters sit on one row that scrolls sideways ([4a2963f](https://github.com/Spippolo-82/Sonora/commit/4a2963f4dba40eafec5adb8e7a1f1e2dda05d175))

### FIXED
- Theme names no longer cut off in the theme picker ([b3c4185](https://github.com/Spippolo-82/Sonora/commit/b3c4185073508f1b2f5286078413442e948f110d))

## 4.0.1

### NEW
- A music server's home networks can be IP subnets too, filled in with "Current subnet" without the location permission ([f791eba](https://github.com/Spippolo-82/Sonora/commit/f791ebaa6844b15b028e612302c8b18e5e881a07))
- Multichannel music plays through spatial audio on phones that support it ([7e8a312](https://github.com/Spippolo-82/Sonora/commit/7e8a312cfad2b0ba55f0227549d058624a7b514c))

### IMPROVED
- Settings, menus, Sleep timer, Rename and App update open as the same bottom sheet as the rest of the app ([a8cb68a](https://github.com/Spippolo-82/Sonora/commit/a8cb68a51d3a9fedf4a4e5687b4bc5fc750c40c2))

## 4.0.0

Every link to the old YMusic interface is gone: every page and every sheet is now built from Sonora's own pieces, and the whole interface finally feels uniform.

### IMPROVED
- Quick controls, Devices, Equalizer, album/artist, Download and Go to sheets share the same header, rows and main button as the rest of the app ([f219d64](https://github.com/Spippolo-82/Sonora/commit/f219d64b052e07bfd5dd76ce981b3c36339f1187))
- The last pieces of the old interface (the separate YouTube Music section and its leftovers) are gone ([f219d64](https://github.com/Spippolo-82/Sonora/commit/f219d64b052e07bfd5dd76ce981b3c36339f1187))
- The device Library's tabs, sorting, albums, artists, genres and empty page match the rest of the app ([cfd26ea](https://github.com/Spippolo-82/Sonora/commit/cfd26ea2a512a29d21a26d0de2ade9bc8a1ce078))

### FIXED
- YouTube trending images reload instead of staying broken ([7bf1b40](https://github.com/Spippolo-82/Sonora/commit/7bf1b401017b60841de0dc2c7c5d96642bb5fbd2))
- A YouTube video keeps its quality button in Now Playing when set to audio only ([82179d7](https://github.com/Spippolo-82/Sonora/commit/82179d7eb62c2bb3ff05893e073d832b0c9bea97))

## 3.11.0

### IMPROVED
- The ⋮ menu of a song opens one sheet everywhere: cover, title, stars on the left and heart on the right, the first actions as tiles ([ce141df](https://github.com/Spippolo-82/Sonora/commit/ce141df6af843c0152cd6f71bcf80954423d19b7))
- ymix, Coffee and the Catalogue are gone from the menu and the app ([0b0156b](https://github.com/Spippolo-82/Sonora/commit/0b0156b22569dbaecc2fde583382f8a8e98443b5))
- A music server's albums, artists and songs open in one list page, and its genres show as tiles ([7b9b443](https://github.com/Spippolo-82/Sonora/commit/7b9b443d9b4f6719d3beb7e16835d179cf44ed67))
- YouTube feeds' filters, error and empty pages and pull to refresh match the rest of the app ([1d33340](https://github.com/Spippolo-82/Sonora/commit/1d333403ca9e0c644c61342920dc7202dee5083e))

### FIXED
- Images missing in the Home's YouTube shelves, such as Trending music ([a82e285](https://github.com/Spippolo-82/Sonora/commit/a82e2857624a9d6357189a3204fc30af47e36bd1))

## 3.10.0

### NEW
- Select several songs in the queue with a long press, then play them next, add them to a mixed playlist or remove them ([7effa34](https://github.com/Spippolo-82/Sonora/commit/7effa3410f37f01c58f554c6547b5d97c2e713d1))
- The queue's swipes have their own settings in Personalization, and its menu follows your song menu's order ([5ca2e67](https://github.com/Spippolo-82/Sonora/commit/5ca2e67e44c743ea54027a06f66ab84305573bc8))

### IMPROVED
- The song playing now is highlighted in the Library and in the server's song lists, as in the queue ([5ca2e67](https://github.com/Spippolo-82/Sonora/commit/5ca2e67e44c743ea54027a06f66ab84305573bc8))
- The queue's rows match the Library's, with the reorder handle at the end ([5ca2e67](https://github.com/Spippolo-82/Sonora/commit/5ca2e67e44c743ea54027a06f66ab84305573bc8))
- Settings, Sources and More use the same rows, with standard switches and text ([e3e9c26](https://github.com/Spippolo-82/Sonora/commit/e3e9c269d25e15e3486c7cf004c793215327e550))
- Downloads is a list of rows with filter pills, the format on each row and a round Retry ([7104281](https://github.com/Spippolo-82/Sonora/commit/7104281d5a1c855f089d3b273ca1b7c41ffb4f6d))
- Play again and Listening overview use the same rows as the rest of the app; Play again keeps the strip of each queue's covers ([c828231](https://github.com/Spippolo-82/Sonora/commit/c828231476121fcb34075309c433e6de09865548))
- The YouTube library and YouTube album, playlist and channel pages use the app's own pages and buttons ([2389f5f](https://github.com/Spippolo-82/Sonora/commit/2389f5fbcb0f7a04bb8b001a0ec3e04f831e461f)) ([fc56732](https://github.com/Spippolo-82/Sonora/commit/fc5673221a0b17b9db37532f05afc01073bf9b0f))

## 3.9.0

### IMPROVED
- The cover's color reaches the top of the screen on the homes and on album, artist and playlist pages, behind the bars and the status bar ([8f526f0](https://github.com/Spippolo-82/Sonora/commit/8f526f098c6ff720ba7732828abd87faaea6a9f7))
- Now Playing fills the screen up to the status bar ([8f526f0](https://github.com/Spippolo-82/Sonora/commit/8f526f098c6ff720ba7732828abd87faaea6a9f7))
- Sharing lyrics shows the lines to pick only after a tap on Choose lines ([8f526f0](https://github.com/Spippolo-82/Sonora/commit/8f526f098c6ff720ba7732828abd87faaea6a9f7))

## 3.8.0

### IMPROVED
- Now Playing is rebuilt around a large cover: title with its heart, format and source, shuffle and repeat beside the controls, the output device and your buttons at the bottom ([257eadf](https://github.com/Spippolo-82/Sonora/commit/257eadff557351b0f0a186f267a41e47811df5dc))
- The queue opens in a sheet from its button, with the same rows as every other list ([257eadf](https://github.com/Spippolo-82/Sonora/commit/257eadff557351b0f0a186f267a41e47811df5dc))
- YouTube videos always offer the quality choice, audio only included, next to the queue ([257eadf](https://github.com/Spippolo-82/Sonora/commit/257eadff557351b0f0a186f267a41e47811df5dc))
- The sound bars can play behind a song, and turn off in the player settings ([257eadf](https://github.com/Spippolo-82/Sonora/commit/257eadff557351b0f0a186f267a41e47811df5dc))

### FIXED
- A new search opens its results from the top ([cbac962](https://github.com/Spippolo-82/Sonora/commit/cbac962cb70c15210d6f7a556df9100e75eebd6f))

## 3.7.0

### NEW
- One search for every source: recent searches, suggestions, results by kind and YouTube with its filters, all in the same screen ([f2fd206](https://github.com/Spippolo-82/Sonora/commit/f2fd2063df247e7a361b19f8f23051a139348bda))
- Android Auto search lists the best match first, then songs, albums and artists ([f2fd206](https://github.com/Spippolo-82/Sonora/commit/f2fd2063df247e7a361b19f8f23051a139348bda))

### IMPROVED
- Personalize Home is a bottom sheet: each shelf with its source and a switch, its items and rows one tap away ([eab0cde](https://github.com/Spippolo-82/Sonora/commit/eab0cde6d27998ac0bd325ad91bd398887191c40))

### FIXED
- The app opens on the Home again, not on the last source you used ([35995e4](https://github.com/Spippolo-82/Sonora/commit/35995e4d42870ec085500e1ae0945f82c55150f3))
- ListenBrainz shelves on the Home say why they are empty and offer to retry or reconnect, instead of disappearing ([1b08fda](https://github.com/Spippolo-82/Sonora/commit/1b08fda153146324b16471d4e8f3d4fa61bd0c5f))

## 3.6.0

### IMPROVED
- Every Home shelf looks like the YouTube home: a bold title with a round button to see all, rounder covers and titles on two lines ([a05e1d9](https://github.com/Spippolo-82/Sonora/commit/a05e1d9306db72fab50604c83846340ff103612e))
- Artists show as round covers and YouTube videos with their duration on the Home ([a05e1d9](https://github.com/Spippolo-82/Sonora/commit/a05e1d9306db72fab50604c83846340ff103612e))
- Server playlists on the Home show their cover and their song count ([a05e1d9](https://github.com/Spippolo-82/Sonora/commit/a05e1d9306db72fab50604c83846340ff103612e))
- The cards to create a playlist are dashed tiles, so they no longer look like an empty playlist ([a05e1d9](https://github.com/Spippolo-82/Sonora/commit/a05e1d9306db72fab50604c83846340ff103612e))

## 3.5.0

### IMPROVED
- The YouTube home shows each section as a row you swipe sideways: songs in columns, playlists and videos as cards, round channels, moods as colored tiles ([3b14aed](https://github.com/Spippolo-82/Sonora/commit/3b14aed34018a659e4b4aa7b7c41fe3bd8eab27b))
- The tabs on top of the YouTube home are filled pills, the chosen one in the accent ([3b14aed](https://github.com/Spippolo-82/Sonora/commit/3b14aed34018a659e4b4aa7b7c41fe3bd8eab27b))

### FIXED
- A featured video's Play button keeps its label on narrow phones ([3b14aed](https://github.com/Spippolo-82/Sonora/commit/3b14aed34018a659e4b4aa7b7c41fe3bd8eab27b))

## 3.4.0

### IMPROVED
- Album, artist and playlist pages open with a head in the cover's colors, their details in a pill and the same round buttons as the home ([7db3883](https://github.com/Spippolo-82/Sonora/commit/7db3883fae3e3a496cb7d6dcd9f29a8a71883a43))
- Songs, albums, artists and episodes look the same in every list: one cover size, the source's icon, the duration and the menu at the end ([650667e](https://github.com/Spippolo-82/Sonora/commit/650667e1b168174a90148ca82a13b2c8f48d130e))
- Podcast episodes show how far you listened with a bar, and fade once played ([650667e](https://github.com/Spippolo-82/Sonora/commit/650667e1b168174a90148ca82a13b2c8f48d130e))

### FIXED
- The details pill no longer cuts a long detail short when there is room for it ([7db3883](https://github.com/Spippolo-82/Sonora/commit/7db3883fae3e3a496cb7d6dcd9f29a8a71883a43))

## 3.3.0

### NEW
- Every menu entry has its icon, the same one for the same command everywhere ([6c85cf0](https://github.com/Spippolo-82/Sonora/commit/6c85cf04278a9a83e52e8ea5a14e4c84bbd588b9))
- The featured item on top of every home has a heart for albums and videos, and Share for videos and podcasts ([a752d66](https://github.com/Spippolo-82/Sonora/commit/a752d6602ed7b718f4d11c2ff2a98f5e47c8c76f))

### IMPROVED
- The featured item on top of every home is tinted with its cover's colors, its details in a pill with icons, album durations included ([a752d66](https://github.com/Spippolo-82/Sonora/commit/a752d6602ed7b718f4d11c2ff2a98f5e47c8c76f))

### FIXED
- During a live room, Queue next and Queue last are greyed out in the action sheet too ([6c85cf0](https://github.com/Spippolo-82/Sonora/commit/6c85cf04278a9a83e52e8ea5a14e4c84bbd588b9))

## 3.2.1

### NEW
- Share songs, albums, artists and playlists as a card picture or a link ([abca45e](https://github.com/Spippolo-82/Sonora/commit/abca45e63588c92519734286654b88d479ab87e3))
- Share a card with the lyrics lines you pick from the song that plays ([abca45e](https://github.com/Spippolo-82/Sonora/commit/abca45e63588c92519734286654b88d479ab87e3))
- Music servers: public share links with expiry, description and downloads, on an address you choose for shared links ([abca45e](https://github.com/Spippolo-82/Sonora/commit/abca45e63588c92519734286654b88d479ab87e3))
- Settings, Extensions: turn the app's extra features on or off, starting with Share ([1e32405](https://github.com/Spippolo-82/Sonora/commit/1e3240520a7526a412c48f21d23898c2ae5f990c))
- Share's own settings in Extensions: card pictures, links and card colors ([5fe1294](https://github.com/Spippolo-82/Sonora/commit/5fe1294da6e37ffccd0c374d9dbd59c18578df7a))
- A new share sheet: card previews to swipe, cards colored from the cover, lyrics cards for any song ([551a759](https://github.com/Spippolo-82/Sonora/commit/551a7594673af35ab58fc38196532a2105664632))
- Extensions also turns SponsorBlock, scrobbling, Connect and podcasts on or off ([61870b2](https://github.com/Spippolo-82/Sonora/commit/61870b2c1650ef036865ba0730b02eee4253d1b5))

## 3.1.1

### FIXED
- Material You now switches between light and dark with the system ([1c6bc92](https://github.com/Spippolo-82/Sonora/commit/1c6bc9231b428e339dd03cebc03d852e28a76ba0))

## 3.1.0

### NEW
- Search and Home show results from every source you have switched on ([04e0d47](https://github.com/Spippolo-82/Sonora/commit/04e0d47dbb2ffdb081da308f896825ec3cf1fd53))
- Navidrome: favorites and ratings through its own API, with play counts, bitrate and format ([3ebdeac](https://github.com/Spippolo-82/Sonora/commit/3ebdeac7f576714624e97614591563c68fac27c4))

### IMPROVED
- Less memory used by large album covers ([216124e](https://github.com/Spippolo-82/Sonora/commit/216124ef4d1e62f40c86fefdd88bba0f6b38797d))
- A smaller, leaner app inside ([9883d2e](https://github.com/Spippolo-82/Sonora/commit/9883d2e5cbfa2de743bf1733477d6df7c3fa95a1))

## 3.0.1

### FIXED
- Home sections dragged in Customize Home stay where you put them ([e141cd2](https://github.com/Spippolo-82/Sonora/commit/e141cd2ab8dca10227a5629c35ac7ad3df821e35))

### IMPROVED
- Now Playing shows five buttons before ⋮ ([bd8f2fa](https://github.com/Spippolo-82/Sonora/commit/bd8f2faa97b4bcacba4989ff82408c15168280a6))

## 3.0.0

### IMPROVED
- Sonora is rebuilt on separate pieces for each source and feature: same screens, a sturdier base for what comes next ([47741d5](https://github.com/Spippolo-82/Sonora/commit/47741d5113322f6bf56c09c8f5360caaed436c3b))
- Android Auto shows the tabs and searches of the sources you have ([2b794b9](https://github.com/Spippolo-82/Sonora/commit/2b794b950fbd0a88046bf6d9f2dcc6cc2ab7caf7))

### FIXED
- Fewer network errors after the app sat idle ([dd423cb](https://github.com/Spippolo-82/Sonora/commit/dd423cb9725ff35e9bc2b237e258dd0f07c8c6d4))

## 2.5.10

### NEW
- Make a playlist or a smart playlist from the Library and from a new Your playlists shelf on the Home ([5b9ffb5](https://github.com/Spippolo-82/Sonora/commit/5b9ffb5738d947d28a75fea4080f81b044a4e8a2))
- Smart playlists offer only the rules every chosen source can answer, plus length, rating and favorite; over Navidrome alone they take all of Navidrome's rules and are saved on the server ([5b9ffb5](https://github.com/Spippolo-82/Sonora/commit/5b9ffb5738d947d28a75fea4080f81b044a4e8a2))
- Make a mixed playlist from the Library and the Home, then fill it from the song menu ([f51fba3](https://github.com/Spippolo-82/Sonora/commit/f51fba3b9bcffd1291e0c6972aeb28c71f1c1ff1))

### FIXED
- Smart playlists over more than one source open again, and they show in the Library ([5b9ffb5](https://github.com/Spippolo-82/Sonora/commit/5b9ffb5738d947d28a75fea4080f81b044a4e8a2))
- Linux: clicking the tray icon in KDE opens the mini player again, and right click shows the player menu ([36f7c65](https://github.com/Spippolo-82/Sonora/commit/36f7c6573341f728fa75c0404837d9ccaccba8ae))

## 2.5.9

### NEW
- Lyrics for songs in a WebDAV folder, from a .lrc file beside the song or from its tags ([97d41d0](https://github.com/Spippolo-82/Sonora/commit/97d41d08ee91c8d4b08b2169aa04327ca39b9e1e))

## 2.5.8

### NEW
- Smart playlists can take YouTube songs: your liked songs and those heard in Sonora ([aa5ae17](https://github.com/Spippolo-82/Sonora/commit/aa5ae172f3249757568b6a47938af370f5115c20))
- Radio for songs in a WebDAV folder: similar artists, genre and era, like the device radio ([69bc2d5](https://github.com/Spippolo-82/Sonora/commit/69bc2d5d12ee431d5d2faae0e506b6d5d7ca0c58))

## 2.5.7

### NEW
- Add a source: one list with every music server kind plus YouTube, this device and podcasts when they are off ([892d2f3](https://github.com/Spippolo-82/Sonora/commit/892d2f35920d20b60643cb9e93d32b481a5cb80c))
- Edit the tags and cover of songs in a WebDAV folder; a file changed on the folder meanwhile is never overwritten ([058b7c5](https://github.com/Spippolo-82/Sonora/commit/058b7c54cb423c4b696b1e36f7c3356993f13f34))
- WebDAV folders as a source (Nextcloud, ownCloud, a NAS): albums, artists and covers from the files' tags, read once and kept up to date ([edbdaec](https://github.com/Spippolo-82/Sonora/commit/edbdaec51f7d548c79c8cb598690b7ce2550aab5))
- Radio from any song on the device: similar songs from your library, helped by Last.fm or ListenBrainz when connected ([b532e39](https://github.com/Spippolo-82/Sonora/commit/b532e39d4d54ac5e3d2946da39f70c4e05780bad))
- Every source and linked service shows its own logo: Navidrome, Jellyfin, Plex, YouTube, Last.fm, ListenBrainz; adding a source starts from a list of every kind ([0f745d3](https://github.com/Spippolo-82/Sonora/commit/0f745d3c0ecfc4abf9a345f35e337745c9cb41e8))
- Smart playlists can mix sources: this device and your music servers together, picked in the editor ([70446c7](https://github.com/Spippolo-82/Sonora/commit/70446c755d0a114f2eff41f215c1db5b1e1d124f))

## 2.5.6

### NEW
- Settings: a Storage page showing what Sonora takes on the device, with buttons to empty the song and image caches ([4a88f0f](https://github.com/Spippolo-82/Sonora/commit/4a88f0f29efd6d354aacd1d5bdb11a439ad77c2b))

## 2.5.5

### NEW
- Backup: save accounts, servers, scrobbling, podcasts and settings to a password-protected file and restore it on any device ([7dee2a2](https://github.com/Spippolo-82/Sonora/commit/7dee2a233e9a566908e2f81fabb8c37ad277ec6f))
- Sync now in Fonti e account, plus a choice of when pages update: every time they open, at intervals, or only by hand ([b148238](https://github.com/Spippolo-82/Sonora/commit/b148238ba752e0768a84575cba7ce82ac74cb5e5))
- Home: playlists recommended by ListenBrainz, played from your server, device or YouTube ([066b2f1](https://github.com/Spippolo-82/Sonora/commit/066b2f10142d1feb5a4eaa63c449c3e5d0795633))
- Home: artists recommended by ListenBrainz, split into those already in your sources and those to discover ([5ed4873](https://github.com/Spippolo-82/Sonora/commit/5ed4873917491be2d71a4d804161bebb89fe713e))

### IMPROVED
- Library: the Podcasts tab can add a podcast and import or export an OPML list ([b5d1e2e](https://github.com/Spippolo-82/Sonora/commit/b5d1e2e0d217ef5cb6e51d95005004650246da3a))
- Home: the recommended artists change every two weeks instead of on every open ([a9c231f](https://github.com/Spippolo-82/Sonora/commit/a9c231f677a5067610cbff119a759cbc83ecedd5))
- Accounts, servers, scrobbling and podcasts can be sent from any device to any other with a QR code, so a computer can set up a new phone ([6b74590](https://github.com/Spippolo-82/Sonora/commit/6b7459005cd0fd94123cba7e59a0df73c8c51c76))
- The app settings can be sent to another device along with the accounts ([62ec24b](https://github.com/Spippolo-82/Sonora/commit/62ec24b03bf84f7bac38f932f1b4f8daeb76e0c1))

### FIXED
- The mini player no longer covers the Save button of the server settings ([1b84843](https://github.com/Spippolo-82/Sonora/commit/1b84843572366defca068d9890dcfcc8f9bd39ab))
- Linking a device by QR code now also brings each server's home address and Wi-Fi networks ([3226c32](https://github.com/Spippolo-82/Sonora/commit/3226c3225fb010e85cf641c1addcdee6f70cd674))

## 2.5.4

### IMPROVED
- Desktop: the log now records app crashes and unexpected closes ([9c29a1a](https://github.com/Spippolo-82/Sonora/commit/9c29a1aad86ee8c6994d2169f1fd762d712b3535))
- Desktop: Report a problem can save the app log to a file ([3dff988](https://github.com/Spippolo-82/Sonora/commit/3dff988364e6457fd0fe671aa9f4e057193b4eec))
- Desktop: the server's home Wi-Fi can be picked on Linux and Windows ([c7cbcee](https://github.com/Spippolo-82/Sonora/commit/c7cbceed39d57fbbc1dfa04dc8f31b76bb8f1bdd))
- Desktop: window buttons can sit on the left or right, and the window corners can be rounded ([d21c37f](https://github.com/Spippolo-82/Sonora/commit/d21c37f81cd4729c148cd5fbfecb3849e71d58a8))

### FIXED
- Desktop: the live bars beside the cover move smoothly again ([5de17bd](https://github.com/Spippolo-82/Sonora/commit/5de17bd52e3b1b0d16af0629c8dda601e180d694))
- Album and library cards no longer cut the start of the artist name at the corner ([ad20d5e](https://github.com/Spippolo-82/Sonora/commit/ad20d5e37903c649f3b6e6995b4b87bb2ef9dc9b))
- Home: server shelves such as Recently added refresh without restarting the app ([b9523b8](https://github.com/Spippolo-82/Sonora/commit/b9523b8bb9c87f9a9c4414197ac7c323bcd3c301))

## 2.5.3

### FIXED
- Play again and Home: the top card no longer shows two Play buttons for a moment when it changes item ([6225c50](https://github.com/Spippolo-82/Sonora/commit/6225c5042baf667becefda843bc16f6bbf3b50ea))
- Now Playing: holding Play again to turn off stop after this track no longer crashes the app ([95216d1](https://github.com/Spippolo-82/Sonora/commit/95216d1892223f30bf5b7ab1f92de1aee22756cc))

## 2.5.2

### IMPROVED
- Report a problem: the log now records app crashes and how the app last closed ([4ee099e](https://github.com/Spippolo-82/Sonora/commit/4ee099e9681f29ee9c6868889ba188a1be65e453))

## 2.5.1

### FIXED
- Now Playing: sliding along the rating bar picks the star under the finger ([c0bc966](https://github.com/Spippolo-82/Sonora/commit/c0bc966be2f556904f44dfd726dca1607c77e807))

## 2.5.0

### NEW
- Hold the mini player for quick controls: heart and stars, sleep timer, speed, device, stop after this track ([af579f4](https://github.com/Spippolo-82/Sonora/commit/af579f4515d990fd702f3bcf5f90fa57d093030b))
- Heart and stars for every song, video and podcast episode: kept on the phone when the source has no favorites or ratings ([a67ddfc](https://github.com/Spippolo-82/Sonora/commit/a67ddfc6787262b71dc1373c096c1e72d60906d6))

### IMPROVED
- Album, playlist and artist pages: dark header with the cover, a Play row with heart and stars, Download as a chip ([a583443](https://github.com/Spippolo-82/Sonora/commit/a5834437aa38d6d3ea63e685a237682a609ab32b))
- Song menus open with the cover, heart and stars; slide along the stars to rate; hold a YouTube card or server song to open its menu ([af579f4](https://github.com/Spippolo-82/Sonora/commit/af579f4515d990fd702f3bcf5f90fa57d093030b))
- Now Playing: the heart pops, the star opens a bar to slide a rating, the sleep timer sits up top, hold Play to stop after this track ([c91df5d](https://github.com/Spippolo-82/Sonora/commit/c91df5d92eeeff50c76926f2388b7e5131104490))
- Library: every source is a filter (none picked shows everything), sort and list/grid in one menu ([6849ffe](https://github.com/Spippolo-82/Sonora/commit/6849ffe25e13f421c10e137f329e8fba34bdc201))
- Forms: Cancel and Save side by side, Save last, in the music server form and the smart playlist editor ([0724d88](https://github.com/Spippolo-82/Sonora/commit/0724d880811cd76b39c407b44cc58f02024b7c7e))

### FIXED
- Adding a music server: the server type can be chosen again ([b6251f1](https://github.com/Spippolo-82/Sonora/commit/b6251f118d4f23ba24198829b0c7778de0e5fd52))

## 2.4.0

### NEW
- UX revision: one Sources and accounts page, and Settings grouped into categories, each on its own page ([ce7fd7c](https://github.com/Spippolo-82/Sonora/commit/ce7fd7ca1587e6a5ada6cfdbafd3f839ef844d85)) ([c3b9065](https://github.com/Spippolo-82/Sonora/commit/c3b90654af85e271dffd39676bebfb51acda8f34))
- Music servers: switch to the home network address automatically on your home Wi-Fi (or, on a computer, when it answers) ([2993744](https://github.com/Spippolo-82/Sonora/commit/2993744515afdf991bbd04665679f7bb6b6e671c))
- Music servers: edit a server's address, user or password, and test its connection ([ce7fd7c](https://github.com/Spippolo-82/Sonora/commit/ce7fd7ca1587e6a5ada6cfdbafd3f839ef844d85))
- Library revision: sources on their own row, several at once, then kinds, a sort menu and a grid view ([e119aad](https://github.com/Spippolo-82/Sonora/commit/e119aad935f35ac9cd090e93037b8d7ebed6ef38))
- Artist, album and playlist pages revised: the same for every source, with large cover, details, Play and Shuffle ([7b92032](https://github.com/Spippolo-82/Sonora/commit/7b92032d99b03a0e66bfaef7a9f7a5a7d9b91bd3))
- Music servers: rate songs, albums and artists with 1 to 5 stars, from their pages, the song menu and Now Playing ([55a8256](https://github.com/Spippolo-82/Sonora/commit/55a8256215f928bd9077d8cac801caefada36c45))

### FIXED
- Music server: songs play again from a server added with an http:// address that redirects to https:// (error E60010) ([7b662b6](https://github.com/Spippolo-82/Sonora/commit/7b662b6fe303b6b27b60889f1322b9747dc7a401))
- Two English messages showed a backslash before an apostrophe ([2993744](https://github.com/Spippolo-82/Sonora/commit/2993744515afdf991bbd04665679f7bb6b6e671c))

## 2.3.5

### FIXED
- Music server: on a phone the album and artist pages show the heart and download under the title, so Play and Shuffle fit ([bd9d5a4](https://github.com/Spippolo-82/Sonora/commit/bd9d5a44b115498eb3cd29ccc0af9aeb24c0c0cb))

## 2.3.4

### NEW
- Music server: a heart on the album page adds the album to your favorites ([2e94426](https://github.com/Spippolo-82/Sonora/commit/2e944266421a378cbeda4f72579d7c88d95c246e))

## 2.3.3

### FIXED
- Settings: sign in to YouTube, switch account or sign out from the new YouTube section ([ae6374f](https://github.com/Spippolo-82/Sonora/commit/ae6374ff88a2b0a5beaee77c4f6a9a7188b5ff83))
- Search: voice dictation no longer empties the bar with no results, and Search everywhere has its own microphone ([47ce0ae](https://github.com/Spippolo-82/Sonora/commit/47ce0aecd06fb8825d3551fb800c3da5eaf8f286))

### IMPROVED
- Menu: sign in to YouTube from the Sources, beside adding a music server ([076088d](https://github.com/Spippolo-82/Sonora/commit/076088d2fb7631219b51a41fda410a00015038d8))

## 2.3.2

### IMPROVED
- Pages: switching page no longer reloads every cover, and fresh content arrives calmly a few seconds later ([4d71159](https://github.com/Spippolo-82/Sonora/commit/4d7115959b10bba08d4f23b5f67904566627441f))

## 2.3.1

### FIXED
- Library: opening Songs no longer crashes the app with a large music server library ([86917cb](https://github.com/Spippolo-82/Sonora/commit/86917cbbb6b577f69cd810a5cdb2112b16d03c4f))

## 2.3.0

### NEW
- Android Auto: Album artists in the music server tab ([750c106](https://github.com/Spippolo-82/Sonora/commit/750c1063091b7b1c32896e6a0a0a5b2a98072cd5))
- Music server: Favorites lists your favorite artists too ([750c106](https://github.com/Spippolo-82/Sonora/commit/750c1063091b7b1c32896e6a0a0a5b2a98072cd5))
- Music server: a heart on the artist's page adds the artist to your favorites ([f8f6195](https://github.com/Spippolo-82/Sonora/commit/f8f6195a128d5b520ad3ae84a6e2beaa3a99b332))

### FIXED
- YouTube: a video no longer freezes after coming back to the app from audio only ([7aa491e](https://github.com/Spippolo-82/Sonora/commit/7aa491e38833c8b5a821d2402348013c8a02f4dc))
- Logs: the exported log no longer contains your music server's credentials ([972f3bf](https://github.com/Spippolo-82/Sonora/commit/972f3bf3098177c2949e652a2e8df96061194c58))
- Android Auto: the artists' letter index lists every letter, not only the first ones ([bec1f13](https://github.com/Spippolo-82/Sonora/commit/bec1f132e494525121ddb10f302e61dbd1a5afc9))

## 2.2.9

### IMPROVED
- Phone: search sits in the top bar of every page, and its back arrow returns where you came from ([680602f](https://github.com/Spippolo-82/Sonora/commit/680602f5faa4827d6e52e3a818e4c0c11689c2a8))
- Phone: the bottom bar's third button is Play again, or any side menu page you pick in Personalization → Menus ([680602f](https://github.com/Spippolo-82/Sonora/commit/680602f5faa4827d6e52e3a818e4c0c11689c2a8))

## 2.2.8

### FIXED
- Library: mixed playlists show up under Playlists, and the device's playlists no longer stay loading ([f3d24ec](https://github.com/Spippolo-82/Sonora/commit/f3d24ecc0394c16901565899f7add878998db3e3))

## 2.2.7

### NEW
- Mixed playlists: save the queue as a playlist with songs from YouTube, your music server, the phone and podcasts ([2f0f751](https://github.com/Spippolo-82/Sonora/commit/2f0f7519269bbdc489308823ace80164574779fb))
- Add any song to a mixed playlist from its menu, and play mixed playlists in Android Auto ([b3b8e96](https://github.com/Spippolo-82/Sonora/commit/b3b8e96b254fd0ab5a9b6b6364cb5fd20fb91b7c))

### IMPROVED
- Now Playing: "Save queue as YouTube playlist" and "Reload player" show only when they apply, and can be ordered or hidden like the other actions ([dd26b97](https://github.com/Spippolo-82/Sonora/commit/dd26b979f8eb219669fba18e99632a5c3b96a230))

## 2.2.6

### FIXED
- Android Auto: the server's mixes showed a triangle instead of a picture ([e48f179](https://github.com/Spippolo-82/Sonora/commit/e48f1792d0794c0f68536dc8682febab7b07da09))
- Fewer "Botguard bypass failed" (E60065) errors on YouTube, from YMusic 4.0.28 ([a964507](https://github.com/Spippolo-82/Sonora/commit/a9645073213b8b5401b50b53f8d7bbf13abae12e))

## 2.2.5

### NEW
- Play again: swipe a card away, with undo ([f580870](https://github.com/Spippolo-82/Sonora/commit/f5808702e423c92e0d6cbb57ef6c3c3e9cd36274))
- Side menu: the Sources section folds away to save space ([f580870](https://github.com/Spippolo-82/Sonora/commit/f5808702e423c92e0d6cbb57ef6c3c3e9cd36274))

### IMPROVED
- Audio formats the phone cannot play by itself (ALAC, DTS, TrueHD and more) now play ([7ac56a0](https://github.com/Spippolo-82/Sonora/commit/7ac56a0848a19ad9cf7b1ebb709aad77c9102958))
- Play again keeps only queues you actually listened to, named after their playlist or album, grouped by day and filterable by source ([6853288](https://github.com/Spippolo-82/Sonora/commit/6853288e2408dba5c1aa674f880ff19b5a916c34))
- Play again resumes every song where you left it, and music server songs still play after the server address or password changes ([6853288](https://github.com/Spippolo-82/Sonora/commit/6853288e2408dba5c1aa674f880ff19b5a916c34))

## 2.2.4

### IMPROVED
- Light, dark and AMOLED themes now follow Material 3: backgrounds and cards take a soft tint of your accent color ([9cdaf79](https://github.com/Spippolo-82/Sonora/commit/9cdaf79fa5d5db82207953878195c099033c8daf))
- Selected items and the song playing stand out more clearly in every theme ([51a03b2](https://github.com/Spippolo-82/Sonora/commit/51a03b23051294e1fe2f55e8dbea7f6417e9a247))

## 2.2.3

### IMPROVED
- Computer: linking a phone uses the fixed port 45819 (TCP and UDP), so a single firewall rule lets it through ([9faa1b8](https://github.com/Spippolo-82/Sonora/commit/9faa1b865ac007d6576463ed707fb2ba475148c5))

## 2.2.2

### NEW
- Computer: Settings → Devices → Receive from a phone shows the code to scan with Sonora on the phone, to bring over the YouTube sign-in, music servers, scrobbling and podcasts ([6a9616a](https://github.com/Spippolo-82/Sonora/commit/6a9616adade3021a8a3a9cd5d6fbcd0ceff50c1e))

## 2.2.1

- Grazie Andrea

### FIXED
- Android Auto: artists and playlists from the music server showed a triangle instead of their picture ([6269f3b](https://github.com/Spippolo-82/Sonora/commit/6269f3b9dded39406aaed7fccab2846613cb017e))
- Playback stopped as soon as the signal dropped; streams now buffer several minutes ahead and resume when the connection is back ([d7e997b](https://github.com/Spippolo-82/Sonora/commit/d7e997b425f61edb49d5a0b6a3889bdeb74cc2f8))

### IMPROVED
- Music server: artists show their picture on the phone too ([6269f3b](https://github.com/Spippolo-82/Sonora/commit/6269f3b9dded39406aaed7fccab2846613cb017e))

## 2.2.0

### NEW
- Android Auto: the lyric line being sung can show in place of the artist (Settings → Android Auto) ([d00a609](https://github.com/Spippolo-82/Sonora/commit/d00a609ee2f7fd57d57f1749fb6f65f70aff07eb))
- Android Auto: Radio from the song playing among the server's mixes ([d00a609](https://github.com/Spippolo-82/Sonora/commit/d00a609ee2f7fd57d57f1749fb6f65f70aff07eb))
- Android Auto: choose which sources the search shows and in what order (Settings → Android Auto) ([2fdf876](https://github.com/Spippolo-82/Sonora/commit/2fdf8769728887252b578bcb8eec0f18cf4b6b06))
- Auto DJ can pick the same artist's songs from both the music server and the phone (Settings → Auto DJ) ([792e42a](https://github.com/Spippolo-82/Sonora/commit/792e42a182f9a95eaa8d1cd02e61ae1a13c4af88))

### IMPROVED
- Android Auto: search results are grouped by source and include the songs on the phone ([2fdf876](https://github.com/Spippolo-82/Sonora/commit/2fdf8769728887252b578bcb8eec0f18cf4b6b06))
- Android Auto: the Auto DJ button also shows for the phone's songs ([d00a609](https://github.com/Spippolo-82/Sonora/commit/d00a609ee2f7fd57d57f1749fb6f65f70aff07eb))
- Listening overview: auto-play is off by default ([da473ca](https://github.com/Spippolo-82/Sonora/commit/da473ca0f9738d8f04132024d564f1d92dee94d5))

## 2.1.8

### FIXED
- Playback stopped with "Something went wrong (E60010)" when the connection to the server dropped; it now says the server can't be reached and resumes by itself when the connection is back ([06274e2](https://github.com/Spippolo-82/Sonora/commit/06274e253b883da131cd80dc02fd4443f4a49fed))

## 2.1.7

### IMPROVED
- Now Playing: up to four colored action buttons, the others in the ⋮ menu ([b6fe4ab](https://github.com/Spippolo-82/Sonora/commit/b6fe4ab661d10684a05b06d989bf0dba65cce578))
- Side menu: sources turn on and off with a switch, as in Settings ([bc9a8cc](https://github.com/Spippolo-82/Sonora/commit/bc9a8ccfb22e390dd35cb98ca961482b44a0d7b5))

## 2.1.6

### IMPROVED
- Now Playing: one row of buttons at the bottom, chosen and ordered in Personalization; a button that doesn't apply to what's playing gives its place to the next ([17d15b0](https://github.com/Spippolo-82/Sonora/commit/17d15b0c0e3fa6e46a165892455e4ced60543d0b)) ([f4c7145](https://github.com/Spippolo-82/Sonora/commit/f4c714576a5bfc6dda9eb619f38da3f2a0329ace))
- Now Playing: the devices button is one of those buttons, and can be moved or hidden ([f4c7145](https://github.com/Spippolo-82/Sonora/commit/f4c714576a5bfc6dda9eb619f38da3f2a0329ace))
- Listen there and listen here are now tiles that show where the music goes ([6d4d0e0](https://github.com/Spippolo-82/Sonora/commit/6d4d0e02e3fe4ee6fda4a39b0f5f234c6dc0e8b6)) ([f4c7145](https://github.com/Spippolo-82/Sonora/commit/f4c714576a5bfc6dda9eb619f38da3f2a0329ace))

## 2.1.5

### NEW
- Now Playing: a row of action buttons under the progress bar, chosen and ordered in Personalization ([c6cb00f](https://github.com/Spippolo-82/Sonora/commit/c6cb00ff09a2b379f83bc288377331344a9d8a80))
- Now Playing: a video quality button for that row ([6d53730](https://github.com/Spippolo-82/Sonora/commit/6d53730ab5c2883a4aa107a3bba3c650f815bc2c))
- Personalization: a Video menu to choose and order the actions in a YouTube video's ⋮ menu ([d7ec68e](https://github.com/Spippolo-82/Sonora/commit/d7ec68e2a639f848ea3ef90f08000d813f090bb2))

## 2.1.4

### FIXED
- Now Playing: Go to the channel of a YouTube video did nothing ([3af08c4](https://github.com/Spippolo-82/Sonora/commit/3af08c460504ee292b1aac2cbd03f2e65b7c59ef))

## 2.1.3

### FIXED
- Home: tapping a YouTube video in a shelf, such as For you, did nothing ([021ca24](https://github.com/Spippolo-82/Sonora/commit/021ca246215c70403ccf00c2af2a59527bb14226))
- Artist page: Show more appeared on short biographies and did nothing ([021ca24](https://github.com/Spippolo-82/Sonora/commit/021ca246215c70403ccf00c2af2a59527bb14226))

## 2.1.2

### IMPROVED
- Library opens with your server and YouTube lists as you last saw them, then updates them ([7832519](https://github.com/Spippolo-82/Sonora/commit/7832519d611de119f61f8999595b18cf2adf3ee1))
- Podcasts: the latest episodes and each podcast's page show at once, then update ([7832519](https://github.com/Spippolo-82/Sonora/commit/7832519d611de119f61f8999595b18cf2adf3ee1))
- The featured album at the top of Home shows at once and fades to the next one when it changes ([7832519](https://github.com/Spippolo-82/Sonora/commit/7832519d611de119f61f8999595b18cf2adf3ee1))

## 2.1.1

### IMPROVED
- Home opens with its shelves as you last saw them, then updates them; if it can't, it says so and keeps them ([5d676db](https://github.com/Spippolo-82/Sonora/commit/5d676db4680834ba85eb1d2a3ec8bde4d5c422ea))
- Shelves update smoothly: only the covers that change move, and a scrolled shelf stays where it is ([6e98f4f](https://github.com/Spippolo-82/Sonora/commit/6e98f4f60cd4495f0f9dae18d40a7f48943c2f29))

## 2.1.0

### NEW
- Home: a Quick mixes row starts a mix in one tap, and you choose which mixes it shows ([6a3e129](https://github.com/Spippolo-82/Sonora/commit/6a3e129e4a71c3331f900dcfe211306edb1f972b))
- Smart downloads: favorites and chosen server playlists go offline by themselves, within a space limit and on Wi-Fi if you want ([e07e74a](https://github.com/Spippolo-82/Sonora/commit/e07e74a569b113315a0db67cf5bd07873f6b2818))
- Your year in music, from the listening overview ([5d01b51](https://github.com/Spippolo-82/Sonora/commit/5d01b518d49c97380dda9b0832da49889ad88d60))
- Lyrics for the songs on your phone, from the file or a .lrc beside it, with a choice of source and a timing offset ([18dc382](https://github.com/Spippolo-82/Sonora/commit/18dc382c2a228e84d965e4e52dfe6f1909b5a02a))
- Play again and the listening overview are shared between paired devices ([20e6e12](https://github.com/Spippolo-82/Sonora/commit/20e6e128fee14b72eb82fea56fd10a5a11e10c2e))
- Personalization: Home, player, menus and Android Auto options on one page ([a6b8574](https://github.com/Spippolo-82/Sonora/commit/a6b857491a5a70c66ed61c35f448058606ab9dce))
- Now Playing: show the current lyric line and animated bars, and choose how strong the background blur is ([f3ff264](https://github.com/Spippolo-82/Sonora/commit/f3ff264d0a56d769f907c667abcdb090b70c7320))
- Grid covers can show a heart for favorites and the rating stars ([f696de3](https://github.com/Spippolo-82/Sonora/commit/f696de32d0c4cbb84ac3bf5e881744167cd40e1c))
- Android Automotive: Sonora can be installed on cars with Android built in ([626ffba](https://github.com/Spippolo-82/Sonora/commit/626ffbad6a70c0212114ee20072aa74682708b47))
- Tablets and foldables: the side panel stays beside the content ([04fc742](https://github.com/Spippolo-82/Sonora/commit/04fc74275a751b72c3f46ef78dda18c0fbf0c023))
- Large widget: up next, progress and a heart for the playing song ([f07914b](https://github.com/Spippolo-82/Sonora/commit/f07914b4ea56705799513db42a99ee0950f51a0c))
- Android: Report a problem can share the app log, only if you choose to ([fb652ef](https://github.com/Spippolo-82/Sonora/commit/fb652ef5691e77a615f522f10cb78584e9c737c2))

### IMPROVED
- Listen together keeps every room on the same beat ([772a050](https://github.com/Spippolo-82/Sonora/commit/772a050bbb57bdd902e5fdb13cc302508e36ba6c))
- Queue: undo after removing a song, clearing or replacing the queue ([26cc521](https://github.com/Spippolo-82/Sonora/commit/26cc5219e0f19db723e93d6dc41df4e4a7aaee2f))

## 1.6.5

### NEW
- Swipe a song to the right or left for an action of your choice: play next, add to queue, favorite, add to playlist, download, radio or share ([6a687b3](https://github.com/Spippolo-82/Sonora/commit/6a687b31f00cf43d4ebb87eaa38d94874b803d60))
- Now Playing: choose its background (theme, cover color or blurred cover) and its seek bar (wavy, flat or bars) ([9860a94](https://github.com/Spippolo-82/Sonora/commit/9860a94a47582390a74be22f503da3156159f451))
- Menus: choose and order the actions in a song's menu and what the side menu shows ([770e526](https://github.com/Spippolo-82/Sonora/commit/770e5260e15914b8601b0a81603fbce4e4354f79))
- Now Playing: the heart likes YouTube videos too ([8b24d5f](https://github.com/Spippolo-82/Sonora/commit/8b24d5feca7458a295977ee855dd4cdb44e6a546))

### IMPROVED
- Now Playing: the video quality button sits on the video, beside captions and full screen ([8b24d5f](https://github.com/Spippolo-82/Sonora/commit/8b24d5feca7458a295977ee855dd4cdb44e6a546))

### FIXED
- Search could close the app when a result showed up twice ([9c0fbbf](https://github.com/Spippolo-82/Sonora/commit/9c0fbbfefde52948a97594d6be041d88985a6673))
- Desktop: the always-on-top pin is back at the top right of the window ([8b24d5f](https://github.com/Spippolo-82/Sonora/commit/8b24d5feca7458a295977ee855dd4cdb44e6a546))
- Desktop: the video in the mini player could freeze ([8b24d5f](https://github.com/Spippolo-82/Sonora/commit/8b24d5feca7458a295977ee855dd4cdb44e6a546))

## 1.6.4

### NEW
- Customize Home: set how many items each shelf shows and on how many rows, plus cover size and spacing ([a3b7173](https://github.com/Spippolo-82/Sonora/commit/a3b7173cd5684004b1084f7b3fa8d7cfea9df354))
- Android Auto: choose grid or list for each tab ([a3b7173](https://github.com/Spippolo-82/Sonora/commit/a3b7173cd5684004b1084f7b3fa8d7cfea9df354))

### IMPROVED
- Customize Home and the Android Auto settings: drag a row by its handle to move it ([7c300c6](https://github.com/Spippolo-82/Sonora/commit/7c300c69f8cc6bbfe83d414ed154361dabcbe2fb))

### FIXED
- A device playlist opened as "library empty" when the device had no songs ([0c5fd3e](https://github.com/Spippolo-82/Sonora/commit/0c5fd3ef128bc19d8f2bacd3301a1da6e29379a8))
- Home: a source's name no longer repeats after an empty Highlights block ([a3b7173](https://github.com/Spippolo-82/Sonora/commit/a3b7173cd5684004b1084f7b3fa8d7cfea9df354))

## 1.6.3

### IMPROVED
- Now Playing: video or audio only, and the video quality, are one tap away beside the title ([27104c4](https://github.com/Spippolo-82/Sonora/commit/27104c445c8b35493d47406717081ed1b3001fc2))
- Mini player: shows the video, not only the cover ([27104c4](https://github.com/Spippolo-82/Sonora/commit/27104c445c8b35493d47406717081ed1b3001fc2))
- Desktop: icon buttons say what they do when the pointer rests on them ([d927a89](https://github.com/Spippolo-82/Sonora/commit/d927a89fbac4076be6a740bb4bab6f6112e7a627))
- Desktop: shuffle and repeat appear once, in the player bar ([d927a89](https://github.com/Spippolo-82/Sonora/commit/d927a89fbac4076be6a740bb4bab6f6112e7a627))

### FIXED
- The duration read "--:--" until a song had loaded ([d927a89](https://github.com/Spippolo-82/Sonora/commit/d927a89fbac4076be6a740bb4bab6f6112e7a627))

## 1.6.2

### NEW
- Home: "Customize Home" lets you choose its shelves and their order, several per source ([0a8a723](https://github.com/Spippolo-82/Sonora/commit/0a8a723c001ea855aa1a14d545c4d8d97b183bcc))

### FIXED
- Home: YouTube's section showed nothing; it now shows For you and trending music ([0a8a723](https://github.com/Spippolo-82/Sonora/commit/0a8a723c001ea855aa1a14d545c4d8d97b183bcc))

## 1.6.1

### NEW
- Devices: "Stay reachable" keeps the phone visible to your other devices with the screen off ([9c11e26](https://github.com/Spippolo-82/Sonora/commit/9c11e261e1f22133b02edb63f6f5924b2afcbd54))

## 1.6.0

### NEW
- Library: one Library for all your sources, with playlists, albums, artists, songs and podcasts together ([7e93b2e](https://github.com/Spippolo-82/Sonora/commit/7e93b2efbc22038e814a86af1af3a194b76e7385))
- Home: one Home for all your sources on desktop and tablet too, with YouTube's trending music ([26531ae](https://github.com/Spippolo-82/Sonora/commit/26531aec2ecc7daf4371c93c49af028401129b39))

### IMPROVED
- Menu and side bar: your sources are listed as places to open, with a tick to turn each on or off ([26531ae](https://github.com/Spippolo-82/Sonora/commit/26531aec2ecc7daf4371c93c49af028401129b39))
- Search: a hint before the first search, and the same "Search everywhere" bar on every page ([8fd34c1](https://github.com/Spippolo-82/Sonora/commit/8fd34c1364b2a12ae3d99180f35d0eb36dd5732d))
- Empty pages look the same everywhere ([8fd34c1](https://github.com/Spippolo-82/Sonora/commit/8fd34c1364b2a12ae3d99180f35d0eb36dd5732d))
- YouTube sign-in: a shorter, music-first explanation ([8fd34c1](https://github.com/Spippolo-82/Sonora/commit/8fd34c1364b2a12ae3d99180f35d0eb36dd5732d))
- Settings: server options show only once a server is added; removed switches that did nothing ([8fd34c1](https://github.com/Spippolo-82/Sonora/commit/8fd34c1364b2a12ae3d99180f35d0eb36dd5732d))

## 1.5.9

### IMPROVED
- Devices: far less battery use in the background while looking for devices on Wi-Fi ([b714325](https://github.com/Spippolo-82/Sonora/commit/b7143256916e6c9dea38a1feea71a4a150dd2a66))

## 1.5.8

### FIXED
- Video full screen shows the video alone, without the queue beside it; on desktop it fills the whole screen ([aae4acb](https://github.com/Spippolo-82/Sonora/commit/aae4acb77893ad54fb7bc4b30506ca0f5a7c0977))

## 1.5.7

### FIXED
- Chromecast: stopping the cast stops the music on the device, and it plays on from the same point on this device ([cd986ef](https://github.com/Spippolo-82/Sonora/commit/cd986efbd743d90e4d18509ff33ea9010ae84d02))

### IMPROVED
- Player: "Playing from" shows the playlist, album or artist's name ([bb9e18a](https://github.com/Spippolo-82/Sonora/commit/bb9e18a647bcbf36546dd07672f84b05f8541ff9))
- Play again: one card per playlist, at where you left it, instead of one for every song played ([39d53c4](https://github.com/Spippolo-82/Sonora/commit/39d53c46a898744d3b9cd614c0a5f9028b72c57a))
- Devices sheet: tap This device to end a cast ([cd986ef](https://github.com/Spippolo-82/Sonora/commit/cd986efbd743d90e4d18509ff33ea9010ae84d02))

## 1.5.6

### IMPROVED
- Devices sheet: "Via the internet" switch under Other devices ([66a7c48](https://github.com/Spippolo-82/Sonora/commit/66a7c48516e467d30510df4de8993ac4e784b012))

### FIXED
- Italian: downloads, playback errors, updates and playlist import, backup and restore no longer show in English ([f35e21b](https://github.com/Spippolo-82/Sonora/commit/f35e21b531afc1ed292575b02b561ad5ce891eb6))

## 1.5.5

### NEW
- Android: updates install from inside the app, straight from GitHub releases ([0388478](https://github.com/Spippolo-82/Sonora/commit/0388478280848e87cb587ca0d4e00e52ca2f5279))
- Report a problem in the menu opens a GitHub issue with the app version and device filled in ([0388478](https://github.com/Spippolo-82/Sonora/commit/0388478280848e87cb587ca0d4e00e52ca2f5279))

### FIXED
- Desktop: the UI catalogue no longer shows in the side rail ([0388478](https://github.com/Spippolo-82/Sonora/commit/0388478280848e87cb587ca0d4e00e52ca2f5279))

## 1.5.4

### IMPROVED
- Player: the ⋮ sits in the action row and opens a sheet with the song's actions, playback settings and queue options ([9ca99ee](https://github.com/Spippolo-82/Sonora/commit/9ca99ee9e05f31cbf0a069f4f1da2f48019ccd53))
- Player: the top bar shows where the queue plays from ([03bac04](https://github.com/Spippolo-82/Sonora/commit/03bac04842b71759fb96e44a939994ffaa1318c6))

## 1.5.3

### NEW
- Listening overview in the menu: a month or a year of listening, with minutes, a chart, top tracks, artists and albums, where you listen, auto play of the top tracks and an image to share ([68757cf](https://github.com/Spippolo-82/Sonora/commit/68757cf9729af499d5bbd23f2bf93ea9d2757a84))

## 1.5.2

### IMPROVED
- Phone top bar reads Home, Library or Search next to the menu button, instead of the source's name ([dd39788](https://github.com/Spippolo-82/Sonora/commit/dd39788ba4164a451ce07d4c62c21b1b8e8b3888))

## 1.5.1

### NEW
- Home shows every active source at once: a showcase drawing from all of them, then each source's shelves; the All chip brings it back after picking one source ([56de610](https://github.com/Spippolo-82/Sonora/commit/56de610cd81084684ac4d5687887fd66779dd31a))

## 1.5.0

### NEW
- A menu of sources: switch YouTube, this device, podcasts and each server on or off, and open any playlist from it ([0a7a0e6](https://github.com/Spippolo-82/Sonora/commit/0a7a0e663455dbec809531e05324c24b0bc2ab37))
- Search looks everywhere at once (server, this device, podcasts, YouTube), grouped by kind, with kind and source filters and recent searches ([0a7a0e6](https://github.com/Spippolo-82/Sonora/commit/0a7a0e663455dbec809531e05324c24b0bc2ab37))
- Server library: Favorites, Albums, Songs, Artists, Album artists, Genres and Recently played, with order, favorites and genre filters, grid or list ([0a7a0e6](https://github.com/Spippolo-82/Sonora/commit/0a7a0e663455dbec809531e05324c24b0bc2ab37))
- Chips over Home and Library switch between the active sources ([0a7a0e6](https://github.com/Spippolo-82/Sonora/commit/0a7a0e663455dbec809531e05324c24b0bc2ab37))

### IMPROVED
- Player: the heart sits by the title and the actions in a row under the controls, easy to reach: where it plays, sleep timer with the time left, share, lyrics, queue ([0a7a0e6](https://github.com/Spippolo-82/Sonora/commit/0a7a0e663455dbec809531e05324c24b0bc2ab37))
- The bottom bar keeps Home, Library and Search; everything else is in the menu ([0a7a0e6](https://github.com/Spippolo-82/Sonora/commit/0a7a0e663455dbec809531e05324c24b0bc2ab37))

## 1.3.5

### NEW
- Server Home: a "New smart playlist" card next to "New playlist" ([20e1267](https://github.com/Spippolo-82/Sonora/commit/20e12676d875611386238522d9b535fcf4959d25))
- Smart playlists: pick a rule's genre, artist, album artist or album from a list of what the library holds, or keep typing any value ([dc2d511](https://github.com/Spippolo-82/Sonora/commit/dc2d511b15fda21c172e9d648ab7711f9ad1cd21))

### IMPROVED
- Material 3 Expressive throughout: larger emphasized titles, a short navigation bar, filter chips, tonal colors in the accent's hue ([2b71329](https://github.com/Spippolo-82/Sonora/commit/2b71329f6a3f3bb10366dcea4f34eede7969778d))
- Player: previous, play and next react together as a button group ([2b71329](https://github.com/Spippolo-82/Sonora/commit/2b71329f6a3f3bb10366dcea4f34eede7969778d))
- Volume, sleep timer, caption and sound sliders take the Expressive thick track ([2b71329](https://github.com/Spippolo-82/Sonora/commit/2b71329f6a3f3bb10366dcea4f34eede7969778d))
- Sections and dialogs load with the Expressive morphing indicator ([2b71329](https://github.com/Spippolo-82/Sonora/commit/2b71329f6a3f3bb10366dcea4f34eede7969778d))

## 1.3.4

### IMPROVED
- Player: play, next and previous take the theme's color, with a Material 3 Expressive wavy seek bar ([5152c31](https://github.com/Spippolo-82/Sonora/commit/5152c31b196861ddbf5fd339b477f9c3d9f73ec2))
- The whole app follows Material 3 Expressive: rounder shapes, segmented settings, pill navigation, a floating mini player ([5152c31](https://github.com/Spippolo-82/Sonora/commit/5152c31b196861ddbf5fd339b477f9c3d9f73ec2))

## 1.3.3

### FIXED
- Chromecast: the volume bar stays where you set it ([b0c571a](https://github.com/Spippolo-82/Sonora/commit/b0c571a6032f01046d5f32c4ff175c9ee0467800))
- Chromecast: disconnecting stops the music on the device ([b0c571a](https://github.com/Spippolo-82/Sonora/commit/b0c571a6032f01046d5f32c4ff175c9ee0467800))

## 1.3.2

### NEW
- Servers: give each server a name of your own, shown in the source picker ([0920e34](https://github.com/Spippolo-82/Sonora/commit/0920e34da95cfac5fd2c5a560a8afbe24445baff))
- Settings: Auto DJ, with when to add songs and how many; it also picks from the phone's library ([3396671](https://github.com/Spippolo-82/Sonora/commit/3396671b161a0d5c50e01541f3d80abf26534889))
- Settings: volume normalization by ReplayGain, per song or per album, with preamp and clipping prevention ([3396671](https://github.com/Spippolo-82/Sonora/commit/3396671b161a0d5c50e01541f3d80abf26534889))
- Settings: crossfade up to 30 seconds, no crossfade within an album, fade on play and pause ([3396671](https://github.com/Spippolo-82/Sonora/commit/3396671b161a0d5c50e01541f3d80abf26534889))
- Settings: music server streaming quality, separately on Wi-Fi and on mobile data ([3396671](https://github.com/Spippolo-82/Sonora/commit/3396671b161a0d5c50e01541f3d80abf26534889))
- Settings: skip songs that can't play ([3396671](https://github.com/Spippolo-82/Sonora/commit/3396671b161a0d5c50e01541f3d80abf26534889))

### FIXED
- Chromecast: casting starts on newer Chromecasts and Google TV devices ([4cafbc0](https://github.com/Spippolo-82/Sonora/commit/4cafbc0a6a0db1dd72e51133e1c3f590d4e11d91))
- Chromecast: a song the device can't play is sent again as MP3, or through the phone ([4cafbc0](https://github.com/Spippolo-82/Sonora/commit/4cafbc0a6a0db1dd72e51133e1c3f590d4e11d91))

## 1.3.1

### NEW
- Navidrome: create and edit smart playlists that fill themselves from rules, shared with Feishin and the web UI ([6b73b1e](https://github.com/Spippolo-82/Sonora/commit/6b73b1ed960a8c3455d50df03f768bfe28962f76))

### FIXED
- Desktop: maximizing the window no longer hides the close, minimize and maximize buttons ([f72642e](https://github.com/Spippolo-82/Sonora/commit/f72642e9fadb4666498b429d5e07c8e54c83db2e))
- Desktop: the server picker shows once, in the side bar ([f72642e](https://github.com/Spippolo-82/Sonora/commit/f72642e9fadb4666498b429d5e07c8e54c83db2e))
- Android widget: shows Sonora's name ([9674ec6](https://github.com/Spippolo-82/Sonora/commit/9674ec632870ebf0fe58315eb1a5d16f8a880d77))

### IMPROVED
- Desktop: the new Sonora icon for the installer, Start menu and taskbar ([936a358](https://github.com/Spippolo-82/Sonora/commit/936a35889ecc3d7ab739a812ce100680322cf8e8))

## 1.3.0

### NEW
- Android Auto: choose the car's tabs and their order in Settings; the ones that don't fit go under More ([32c156b](https://github.com/Spippolo-82/Sonora/commit/32c156bbb434cf1c3180d33947a8510b87e57310))
- Android Auto: a YouTube tab with For you and trending music, and your account library when signed in ([32c156b](https://github.com/Spippolo-82/Sonora/commit/32c156bbb434cf1c3180d33947a8510b87e57310))
- Android Auto: choose what the Home tab shows, YouTube's For you included ([32c156b](https://github.com/Spippolo-82/Sonora/commit/32c156bbb434cf1c3180d33947a8510b87e57310))
- Android Auto: your music server's mixes and the phone's smart playlists ([32c156b](https://github.com/Spippolo-82/Sonora/commit/32c156bbb434cf1c3180d33947a8510b87e57310))
- Android Auto: “Play…” by voice looks in your music server, your phone and your podcasts first, YouTube Music last, in the order you set ([32c156b](https://github.com/Spippolo-82/Sonora/commit/32c156bbb434cf1c3180d33947a8510b87e57310))
- Theme: colors from the wallpaper on Android 12 and later ([4e91d0d](https://github.com/Spippolo-82/Sonora/commit/4e91d0d9b0a3ef6bf6e3401f2f1b91f11bb2fefe))
- New app icon ([c0a8cdc](https://github.com/Spippolo-82/Sonora/commit/c0a8cdc94bdd64d332701f9efa6cae175f3cbf44))

### IMPROVED
- Material 3 Expressive look, with livelier motion and a new loading indicator ([a8f5548](https://github.com/Spippolo-82/Sonora/commit/a8f55485aafa868fd49ec4fa93ebe5af1860e060))
- Material Symbols icons throughout the app ([4f9eff6](https://github.com/Spippolo-82/Sonora/commit/4f9eff6a67b00d7a2a1dd66f12becfbc649003d4))

## 1.2.8

### FIXED
- Android Auto: album covers from your music server and podcast artwork now show up ([1feb4ad](https://github.com/Spippolo-82/Sonora/commit/1feb4ad8d6e201f135a121685c148dce1bb987cf))

## 1.2.7

### NEW
- Android Auto: a Podcasts tab with the latest episodes and every podcast you follow, resuming where you left off ([90e8f82](https://github.com/Spippolo-82/Sonora/commit/90e8f82bf8f9ba51ef8cba2c90c80089bbdc3f82))

### FIXED
- Android Auto: with a music server signed in, no tab is cut off any more (YT Music moves into Library) ([90e8f82](https://github.com/Spippolo-82/Sonora/commit/90e8f82bf8f9ba51ef8cba2c90c80089bbdc3f82))
- Android Auto: a server or podcast added while connected shows up without reconnecting ([90e8f82](https://github.com/Spippolo-82/Sonora/commit/90e8f82bf8f9ba51ef8cba2c90c80089bbdc3f82))

## 1.2.6

### NEW
- Material You theme: colors from the album art of the song playing, in light and dark ([7c5c8d2](https://github.com/Spippolo-82/Sonora/commit/7c5c8d2b6a37c65f9e7720e6147a11763cd96fb8))
- Tap the artist or album in the player to see its songs and albums in a sheet, without leaving the player ([7c5c8d2](https://github.com/Spippolo-82/Sonora/commit/7c5c8d2b6a37c65f9e7720e6147a11763cd96fb8))

### FIXED
- Some texts showed a backslash before apostrophes ([7c5c8d2](https://github.com/Spippolo-82/Sonora/commit/7c5c8d2b6a37c65f9e7720e6147a11763cd96fb8))

### IMPROVED
- Phones: every menu opens as a sheet from the bottom ([7c5c8d2](https://github.com/Spippolo-82/Sonora/commit/7c5c8d2b6a37c65f9e7720e6147a11763cd96fb8))
- Download badges, smart mix tiles and the equalizer follow the theme colors ([7c5c8d2](https://github.com/Spippolo-82/Sonora/commit/7c5c8d2b6a37c65f9e7720e6147a11763cd96fb8))

## 1.2.5

### NEW
- "Start radio" in the player menu for songs from your music server ([d7698a7](https://github.com/Spippolo-82/Sonora/commit/d7698a7d4bf41c3350142c74a4febaa1b92465c1))

### FIXED
- Playback no longer stops with E60012 on a server song the player can't read: it plays as MP3, or the queue moves on ([d7698a7](https://github.com/Spippolo-82/Sonora/commit/d7698a7d4bf41c3350142c74a4febaa1b92465c1))
- Auto DJ, Radio and Radio from the playing song work again on Navidrome, and with downloaded server songs ([d7698a7](https://github.com/Spippolo-82/Sonora/commit/d7698a7d4bf41c3350142c74a4febaa1b92465c1))

## 1.2.4

### NEW
- Server playlists: create, rename and delete them, and add or remove songs from the song menu and the player ([d58922f](https://github.com/Spippolo-82/Sonora/commit/d58922fdd08e472e73920e1470a889c10b6fc63b))
- Smart playlists: build local playlists from rules on artist, genre, year, plays and more, with order and limit ([9332e47](https://github.com/Spippolo-82/Sonora/commit/9332e474d403698d53ca8661e36f7fe7be1f6b8a))

## 1.2.3

### NEW
- One Devices button in the player for this device, linked Sonora devices, Chromecast and TV, and listening together ([5d6a0e9](https://github.com/Spippolo-82/Sonora/commit/5d6a0e91d71857ada9d2ed985e9b68810d7da0d3))
- The local Home shows your music: random albums, queues to resume, recently added, most played ([9a30fda](https://github.com/Spippolo-82/Sonora/commit/9a30fda7b459cdbc39567e75bedeeca65b584877))
- "Your playlists" on the local and server Home, with New playlist on the local one ([a55e4c1](https://github.com/Spippolo-82/Sonora/commit/a55e4c10e7f321eed77c4ecd041303119b050050))

### IMPROVED
- Desktop uses the phone's navigation: pick a source, then its Home, Library and Search ([153ecf1](https://github.com/Spippolo-82/Sonora/commit/153ecf15e7dc36f019afe9eeedbcd007c1208c03))
- Desktop server Home matches the phone's: showcase, mixes and shelves ([153ecf1](https://github.com/Spippolo-82/Sonora/commit/153ecf15e7dc36f019afe9eeedbcd007c1208c03))
- Search sits in the same place for every source and says what it searches ([153ecf1](https://github.com/Spippolo-82/Sonora/commit/153ecf15e7dc36f019afe9eeedbcd007c1208c03))
- YouTube Home has named chips, YouTube Music feeds included; Library is your YouTube library ([7c599b1](https://github.com/Spippolo-82/Sonora/commit/7c599b18c73567799145ff5f3e5b46f8c8e00f89))
- The local Library opens on Albums; the server source shows its address ([5e2e18c](https://github.com/Spippolo-82/Sonora/commit/5e2e18ce3d1e7fe13b3b0ba38560e2553451edda))

## 1.2.2

### NEW
- Named themes: Catppuccin, Dracula, Nord, Gruvbox, Tokyo Night and more, picked from previews, each with its own accents ([3edd2f3](https://github.com/Spippolo-82/Sonora/commit/3edd2f3b1b78089f85029ad428d84ade686b7448)), ([2d76e20](https://github.com/Spippolo-82/Sonora/commit/2d76e2098298a6ad4ca5364f5963dc8d1650ad19))
- Tap the song title in the player to go to its album, artist or YouTube channel; the artist and the album, now on its own line, open right away ([5a8ea6e](https://github.com/Spippolo-82/Sonora/commit/5a8ea6e5867918a77946f26e66217bfd9b6b4da7)), ([fd4078f](https://github.com/Spippolo-82/Sonora/commit/fd4078f6b416e26be62b19840750768abdb0c307)), ([3963dae](https://github.com/Spippolo-82/Sonora/commit/3963dae54b161f25374c630bdf99d378060a745e))

### IMPROVED
- Android: songs start playing sooner ([114c9b1](https://github.com/Spippolo-82/Sonora/commit/114c9b1faabf136dd754555e9687fedabf72c58c)), ([8875c06](https://github.com/Spippolo-82/Sonora/commit/8875c060e57955d3af55dff8eecfecace4c74407))

## 1.2.1

### NEW
- Every source's Home opens on a showcase: YouTube videos, recent queues, server albums, podcasts ([17f8e05](https://github.com/Spippolo-82/Sonora/commit/17f8e05d4a675b368dd28c4b75c373d5a967e93a))
- Podcasts: latest episodes as picture cards, your subscriptions with + to add ([78b2c8e](https://github.com/Spippolo-82/Sonora/commit/78b2c8e3fb8bc0ce8ae8ec0e641b8b009fccd661))
- Bring accounts from your phone to the computer by scanning a QR on the same network: YouTube, music servers, scrobbling, podcasts ([2403c66](https://github.com/Spippolo-82/Sonora/commit/2403c667775aa98043d6142bb77ecb1d1ecb16f1)), ([c72b0cd](https://github.com/Spippolo-82/Sonora/commit/c72b0cd7b54629c44f90e05dff61627563b546a3))
- Cast YouTube videos to a Chromecast ([6951603](https://github.com/Spippolo-82/Sonora/commit/6951603d06e3257c8a4b9f241560052bae517c88))

### FIXED
- Desktop: YouTube sign-in showed no QR code ([2403c66](https://github.com/Spippolo-82/Sonora/commit/2403c667775aa98043d6142bb77ecb1d1ecb16f1))
- Windows: a phone couldn't send music to the computer ([03d46e4](https://github.com/Spippolo-82/Sonora/commit/03d46e4cdf86f530d12f95c21ea57e118c6427f6))

### IMPROVED
- Desktop sign-in works without a phone: using one is an option ([03d46e4](https://github.com/Spippolo-82/Sonora/commit/03d46e4cdf86f530d12f95c21ea57e118c6427f6))

## 1.2.0

### NEW
- Scrobbling to Last.fm, Libre.fm and ListenBrainz ([762dfe4](https://github.com/Spippolo-82/Sonora/commit/762dfe437e1c1171c5e9de38b5f01b112a5a532d), [1103bb3](https://github.com/Spippolo-82/Sonora/commit/1103bb3d8e5cf6e0885059e7d9da97aecd7fcbea))
- Smart mixes from the music server: radio, random, most played, rediscover, favorites, recently added ([534ed19](https://github.com/Spippolo-82/Sonora/commit/534ed19805e034a2f9fc35ded1a4353a2b7b4079))
- Podcasts in the source picker ([e1f6bfe](https://github.com/Spippolo-82/Sonora/commit/e1f6bfef6a5cb17b90c3f732b4104749609d7676))
- Hand off playback to a linked device right from the player ([2c0749c](https://github.com/Spippolo-82/Sonora/commit/2c0749cd0a6d99db0929a056e315973561a5d1cf))
- A favorite heart for server songs, in the player ([3436bc3](https://github.com/Spippolo-82/Sonora/commit/3436bc3a0d76b948e01c4196b2ecca14c7456dc5))
- Server Home opens on an album in the foreground, swipe for the next ([11d2188](https://github.com/Spippolo-82/Sonora/commit/11d218810c3a3e95c84bf9568b12f03f0d064e07))
- Desktop: queue and lyrics in a panel beside the content ([b6d5fad](https://github.com/Spippolo-82/Sonora/commit/b6d5fade45aaa0ac2e8aca1c2ed0f1ab8b97eab8))
- Desktop: a shrunk window turns into a mini player ([405f677](https://github.com/Spippolo-82/Sonora/commit/405f677988da3ae23e4edbe9d903234aa5444526))
- Desktop: search field in the middle of the top bar ([cc588a7](https://github.com/Spippolo-82/Sonora/commit/cc588a7072dcb3dc516f199d774e7271a71065ac), [e2a4231](https://github.com/Spippolo-82/Sonora/commit/e2a4231cff56074f75e5f1580599c915b4f1bc3f))
- Desktop: album, playlist and artist pages with a large header and a track table ([1f58886](https://github.com/Spippolo-82/Sonora/commit/1f588865f7793e536eebaca36ce310497d84496f), [eac930c](https://github.com/Spippolo-82/Sonora/commit/eac930cd75066825a833c63f62ff0cc820f5df93))

### FIXED
- Desktop: server songs, podcasts and Connect streams failed to play (E60021) ([c4e7c92](https://github.com/Spippolo-82/Sonora/commit/c4e7c9261fbd5304d5987730f3debac3a06e42d1))
- Tag editor found nothing on MusicBrainz for video downloads (E94005) ([3b3dc4f](https://github.com/Spippolo-82/Sonora/commit/3b3dc4fc5a4d6987a347df8d89417481aa86eb54), [ac333ba](https://github.com/Spippolo-82/Sonora/commit/ac333ba7e858490b9a192f5c4e80456fd792af09))
- Libre.fm sign-in failed ([1103bb3](https://github.com/Spippolo-82/Sonora/commit/1103bb3d8e5cf6e0885059e7d9da97aecd7fcbea))
- Connect: the pairing emoji overlapped on some phones ([e47193c](https://github.com/Spippolo-82/Sonora/commit/e47193c505dc4dc53d5d6728fc9675f203bb5ed5))
- Phone layout fixes in Connect and Podcasts ([b0c88d3](https://github.com/Spippolo-82/Sonora/commit/b0c88d3ca372806852a76eaaa49e36051e2783bb))

### IMPROVED
- Phones: menus and dialogs open as sheets from the bottom ([3fb32dc](https://github.com/Spippolo-82/Sonora/commit/3fb32dc275e47bf7a1f78547304d3426c156c7fe), [edef15b](https://github.com/Spippolo-82/Sonora/commit/edef15bf88eda90b37bd71fcc687e4b2217d657e))
- Pages slide in as they open and close ([abfa422](https://github.com/Spippolo-82/Sonora/commit/abfa42215492ec5363fe531e9ed1e764db4f8c85))
- Mini players show the video while a video plays ([199872d](https://github.com/Spippolo-82/Sonora/commit/199872d293f70051feb46cfb11b6f9363e92c07d))
- Tag lookup prefers the original album over live and bootleg releases ([ac333ba](https://github.com/Spippolo-82/Sonora/commit/ac333ba7e858490b9a192f5c4e80456fd792af09))

## 1.1.0

The first release of Sonora: YMusic with music servers, for Android, Windows and Linux.

### NEW
- Music servers: Navidrome, Subsonic/OpenSubsonic, Jellyfin/Emby and Plex, several accounts at once ([f0c29cc](https://github.com/Spippolo-82/Sonora/commit/f0c29cc6a7433be404a00b423a0d841cf521bb7c), [91b3afb](https://github.com/Spippolo-82/Sonora/commit/91b3afb84b8cf9f2c169bd334d17e8af4c73d3ca))
- Album, artist and playlist pages for server music ([0e1f09f](https://github.com/Spippolo-82/Sonora/commit/0e1f09f5a3956d9a2210c5f9f9c4387508c1e05c))
- Synced lyrics from the server or LRCLIB, word by word with karaoke, and translations ([e8d9c29](https://github.com/Spippolo-82/Sonora/commit/e8d9c29fbda070f708549009068cd1ce32fa0d7f))
- Download server songs and listen offline ([c12d176](https://github.com/Spippolo-82/Sonora/commit/c12d176c03f3f3dd09f1ba4d826b8d3f647d450c))
- ReplayGain and crossfade ([2081dcd](https://github.com/Spippolo-82/Sonora/commit/2081dcd4d7f6fd76345a92701f4ad1c827e54f72), [b4c6cc5](https://github.com/Spippolo-82/Sonora/commit/b4c6cc562bbe275af3ac194e7dfb0d32c6a6a77a))
- Plays are scrobbled to the music server ([4f7c16c](https://github.com/Spippolo-82/Sonora/commit/4f7c16c1aa9926d45d8467341ae739a858092d17))
- Connect: pass playback between your devices and use one as a remote, on Wi-Fi ([8c27c64](https://github.com/Spippolo-82/Sonora/commit/8c27c64f94296435eba9f35f9e62b2c1e236f48b)) or over the internet ([86f5bf8](https://github.com/Spippolo-82/Sonora/commit/86f5bf8ffa6ce76b739271bc093bbe1b1d22233b))
- Pick up the play queue saved on the music server on any device ([86f5bf8](https://github.com/Spippolo-82/Sonora/commit/86f5bf8ffa6ce76b739271bc093bbe1b1d22233b))
- Listening rooms: listen together in sync with a shared code ([782156f](https://github.com/Spippolo-82/Sonora/commit/782156fcbfc7f8f613f8412787cec8d12b5fd426))
- Cast to Chromecast and DLNA/UPnP speakers and TVs, local files too ([845a520](https://github.com/Spippolo-82/Sonora/commit/845a520468c59c076f5b3baeb6ee0e93ff12e28f))
- Podcasts: search, subscribe, resume episodes, OPML import and export ([990c0d1](https://github.com/Spippolo-82/Sonora/commit/990c0d1640330e8d39bec40bd44fa5ad5253b3a7), [3ca7691](https://github.com/Spippolo-82/Sonora/commit/3ca76917a44e05a119331b6dfed570580be2d629))
- Tag editor for MP3, FLAC and M4A with MusicBrainz details and covers ([b5faba0](https://github.com/Spippolo-82/Sonora/commit/b5faba071726fbfc449bc9b9223b6455adfabc45))
- Android Auto with tabs, search and Auto DJ ([c75c670](https://github.com/Spippolo-82/Sonora/commit/c75c6704a94341c665b7855b8f29abe792671f02))
- Desktop app for Windows (installer and portable) and Linux (AppImage and .deb) ([62c2a94](https://github.com/Spippolo-82/Sonora/commit/62c2a94f8b63cba0516ec4d42a0622c280e9abc5))
