# LeonidaRemote

Independent phone companion for the existing Leonida PS5 story-mode mod menu. Not affiliated with the menu author, Sony or Rockstar. No third-party binaries, game files or assets included.

## Status
Development prototype: mobile browser UI, authenticated HTTP simulator, command catalog, integration research and automated tests. **No PS5 adapter, APK or PS5 ELF yet.** All controls are simulated. The original Leonida menu remains unmodified.

## Run on Windows
Install Python 3, clone this repository and run in PowerShell:

```powershell
git clone https://github.com/chadakenn/LeonidaRemote.git
cd LeonidaRemote
py -3 -m unittest discover -s tests -v
py -3 bridge.py
```

Open http://127.0.0.1:8765 and enter the printed pairing token. For a phone test, use a trusted private Wi-Fi network, run `py -3 bridge.py --host 0.0.0.0`, find the laptop LAN IPv4 address with `ipconfig`, and open `http://LAPTOP-IP:8765` on the phone. Allow Python through Windows Firewall on private networks only if needed. Never expose the plaintext development server to the internet. Stop with Ctrl+C.

See [integration notes](docs/integration.md).
