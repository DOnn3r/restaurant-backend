# Déployer Ô'Délice sur un serveur

Ces fichiers mettent en ligne l'application complète : base PostgreSQL, backend, frontend et HTTPS automatique (Caddy).
Seul Caddy est visible depuis Internet (ports 80 et 443). La base et le backend ne sont pas accessibles de l'extérieur.

## 1. Organisation des dossiers

Les fichiers de déploiement (`docker-compose.yml`, `Caddyfile`, `deploy.sh`, `backup.sh`, `restore.sh`, `.env.example`) se trouvent **à la racine du dossier backend**, à côté de `pom.xml` et du `Dockerfile`. Le frontend est un dossier voisin :

```
restaurant/
├── backend/    ← le projet restaurant-bakend (renommé « backend ») : contient aussi les fichiers de déploiement
└── frontend/   ← le projet frontend (renommé « frontend »)
```

Le dossier du frontend doit s'appeler `frontend`. Sinon, ajoutez dans `.env` : `FRONTEND_DIR=/chemin/vers/le/dossier`.
Toutes les commandes de ce guide se lancent **depuis le dossier `backend`** (`cd restaurant/backend`).

Le dossier `frontend` doit contenir `index.html` et `package-lock.json` fournis avec le paquet de déploiement (titre corrigé et mise à jour de sécurité de `follow-redirects`).

**À ne pas envoyer sur le serveur :** `backend/.idea`, `backend/target`, `frontend/node_modules`, `frontend/dist`.
**Le fichier `.env` de développement** : celui de votre dossier backend a un autre contenu (variables de développement). Sur le serveur, créez un **nouveau** `.env` à partir de `.env.example` (étape 5) et ne réutilisez aucune valeur de l'ancien : il a été partagé hors de votre machine.

## 2. Ce qu'il vous faut

- Un serveur Linux (Ubuntu 22.04 ou 24.04) avec **2 Go de RAM conseillés** (Spring Boot est gourmand) et les ports 80 et 443 ouverts.
- Un nom de domaine avec un enregistrement DNS de type **A** vers l'adresse IP du serveur (pour tester avant, voir l'étape 5).

## 3. Installation de Docker (une seule fois)

```bash
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker $USER   # puis déconnectez-vous et reconnectez-vous
```

## 4. Envoyer le code

Le plus simple : un dépôt GitHub **privé** (sans le `.env`), puis sur le serveur :

```bash
git clone https://github.com/VOTRE-COMPTE/VOTRE-DEPOT.git restaurant
```

Sinon, copiez les dossiers avec `scp` ou un client SFTP, en respectant l'organisation de l'étape 1.

## 5. Configurer et démarrer

```bash
cd restaurant/backend
cp .env.example .env
nano .env          # remplacez toutes les valeurs « changez-moi »
./deploy.sh
```

- `./deploy.sh` refuse de démarrer si un mot de passe est trop court ou encore à sa valeur d'exemple.
- Générez le secret des connexions avec : `openssl rand -base64 48`
- **Test sans domaine** : mettez `DOMAIN=:80` et ouvrez `http://ADRESSE-IP-DU-SERVEUR`. Quand tout marche, remplacez par votre domaine et relancez `./deploy.sh` : le certificat HTTPS est obtenu automatiquement.
- Le premier démarrage prend plusieurs minutes (construction des images), puis le backend met 30 à 60 secondes à être prêt.

## 6. Vérifier

```bash
docker compose ps                         # db, backend, frontend, caddy : « running »
docker compose logs backend | grep -i flyway   # les migrations V1 et V2 doivent être appliquées
```

Ouvrez votre adresse, connectez-vous avec `ADMIN_USERNAME` / `ADMIN_PASSWORD`. L'application démarre **vide** (aucun plat, aucune table) : ajoutez la carte et les tables, puis dans **Équipe** créez les comptes serveur et cuisinier. Faites une commande de test et encaissez-la.

Attention : le compte admin n'est créé **qu'au tout premier démarrage**. Modifier `ADMIN_PASSWORD` dans `.env` plus tard ne change pas le mot de passe déjà enregistré : changez-le depuis l'application.

## 7. Sauvegardes (à faire dès le premier jour)

```bash
./backup.sh      # crée backups/restaurant-AAAA-MM-JJ-HHMM.sql.gz et supprime les sauvegardes de plus de 14 jours
```

Pour une sauvegarde chaque nuit à 2 h : `crontab -e`, puis ajoutez
`0 2 * * * /chemin/complet/restaurant/backend/backup.sh >> /var/log/odelice-backup.log 2>&1`

**Copiez régulièrement le dossier `backups/` hors du serveur** (votre ordinateur, un autre service) : une sauvegarde qui reste sur le même disque ne protège pas d'une panne du serveur.
Pour restaurer : `./restore.sh backups/NOM-DU-FICHIER.sql.gz` (remplace toutes les données actuelles).

## 8. Mettre à jour l'application

```bash
cd restaurant/backend
./backup.sh
git pull            # ou copiez les nouveaux fichiers
./deploy.sh
```

Les migrations de base de données (`V2__payments.sql`, etc.) s'appliquent seules au démarrage du backend.

## 9. Problèmes fréquents

| Symptôme | Cause probable | Que faire |
| --- | --- | --- |
| Pas de HTTPS, avertissement du navigateur | Le DNS ne pointe pas encore vers le serveur, ou les ports 80/443 sont fermés | Vérifiez l'enregistrement A, ouvrez les ports, puis `docker compose logs caddy` |
| Erreur 502 juste après le démarrage | Le backend démarre encore | Attendez 1 minute ; sinon `docker compose logs backend` |
| Le backend redémarre en boucle | Erreur de configuration ou de base | `docker compose logs backend` (cherchez « ERROR ») |
| `required variable ... is missing` | Variable absente du `.env` | Complétez `.env` d'après `.env.example` |
| Montants avec des décimales inattendues | `CURRENCY` et `MONEY_SCALE` incohérents | MGA = `MONEY_SCALE=0`, EUR = `MONEY_SCALE=2` |
| Plus de place sur le disque | Images Docker anciennes | `docker image prune -f` |

## 10. Limites connues (à connaître avant d'ouvrir à de vrais clients)

- **La connexion n'est pas protégée contre les essais répétés** de mots de passe : choisissez des mots de passe longs (l'application n'impose que 6 caractères pour les comptes du personnel : prenez-en davantage ; 12 sont imposés pour l'admin à l'installation) et supprimez les comptes de test.
- **Pas de mode hors-ligne** : si la connexion du restaurant coupe, plus rien ne fonctionne.
- Le routeur du frontend (`react-router` 6) a des avis de sécurité dont la correction demande une version majeure. Les cas concernés (redirections ouvertes, rendu serveur) ne s'appliquent pas aux usages actuels de l'application, mais une mise à niveau reste à prévoir.
- Deux encaissements envoyés **exactement en même temps** sur la même commande depuis deux appareils ne sont pas verrouillés côté serveur ; un seul appareil à la fois est protégé par le bouton qui se désactive.
- Ce paquet met en ligne l'**application de gestion** (derrière connexion). Il ne crée pas de page publique visible dans Google : pour cela, il faut une page vitrine séparée.
