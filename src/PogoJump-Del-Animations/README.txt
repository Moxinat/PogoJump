PogoJump – Del 0.2.7 animation integration
Prepared for Moxinat/PogoJump main at 203476edb91538b34192ae2a51e3d2b7bd122b5e.

1. Extract this ZIP outside the repository.
2. Run from PowerShell (adjust the paths):
   py "C:\path\to\extracted\install.py" "C:\Users\Moxinat\IdeaProjects\PogoJump"
3. In the repository: .\gradlew build
4. Review git status / git diff, test in Hytale, then commit and push.

Alternatively, upload only the src/main/resources contents to the corresponding GitHub paths,
and ask for the code integration to be committed after the asset upload.

Original model/animation/texture assets are extracted byte-for-byte from Del's JAR.
The installer preserves the current Main WASD, cooldowns, jump timing, crouch and half-force bounce logic.
It changes FOOT_OFFSET to 0 as in Del's JAR and binds the animations to current timing events.
No automatic Git commit or push. No full compile or ingame test performed here.
