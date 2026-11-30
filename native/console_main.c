/* Console entry point for loaders without argv support. */
#include <stdio.h>
#include <string.h>
int probe_main(int argc, char **argv);
#ifndef TOKEN_PATH
#define TOKEN_PATH "/data/leonidaremote/token.txt"
#endif
int main(int argc, char **argv) {
    if (argc > 1) return probe_main(argc, argv);
    char token[132];
    FILE *f = fopen(TOKEN_PATH, "r");
    if (!f) { fprintf(stderr, "Create a random pairing token in %s first.\n", TOKEN_PATH); return 2; }
    if (!fgets(token, sizeof token, f)) { fclose(f); return 2; }
    int trailing = fgetc(f); fclose(f);
    if (trailing != EOF) { fprintf(stderr, "Invalid token file\n"); return 2; }
    token[strcspn(token, "\r\n")] = 0;
    char *args[] = { "LeonidaRemote-probe", token, "--lan", NULL };
    return probe_main(3, args);
}
