#!/usr/bin/env bash
# Gives GitHub the key that signs the releases. The first time it makes the key and keeps it in pass, from then on it
# uses that one. Without the key and its password no update can be installed over the app, so back up your password store.
# Needs pass, gh (logged in) and keytool, which `nix develop` brings.
set -euo pipefail
umask 077

repo=sveitser/chucken
key=chucken/keystore               # in base64
password=chucken/keystore-password

for tool in pass gh keytool; do
  command -v "$tool" > /dev/null || { echo "$tool is missing" >&2; exit 1; }
done
gh auth status > /dev/null || { echo "Log in first: gh auth login" >&2; exit 1; }

dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
jks=$dir/chucken.jks

# Looks for the file, as a key that cannot be decrypted right now must not be replaced by a new one.
stored() { [ -e "${PASSWORD_STORE_DIR:-$HOME/.password-store}/$1.gpg" ]; }

if stored "$key"; then
  echo "Using the key in pass: $key"
else
  echo "Making a new key"
  stored "$password" || pass generate --no-symbols "$password" 40 > /dev/null
  KEYSTORE_PASSWORD=$(pass show "$password")
  export KEYSTORE_PASSWORD
  keytool -genkeypair -keystore "$jks" -alias chucken -keyalg RSA -keysize 4096 -validity 20000 \
    -dname CN=Chucken -storepass:env KEYSTORE_PASSWORD
  base64 < "$jks" | pass insert --multiline "$key" > /dev/null
fi

# What goes to GitHub is what pass gives back, once it has been seen to open.
KEYSTORE_PASSWORD=$(pass show "$password")
export KEYSTORE_PASSWORD
pass show "$key" | base64 --decode > "$jks"
keytool -list -v -keystore "$jks" -alias chucken -storepass:env KEYSTORE_PASSWORD | grep SHA256:

base64 < "$jks" | gh secret set KEYSTORE_BASE64 --repo "$repo"
printf %s "$KEYSTORE_PASSWORD" | gh secret set KEYSTORE_PASSWORD --repo "$repo"
echo "Done. $repo can sign releases now."
