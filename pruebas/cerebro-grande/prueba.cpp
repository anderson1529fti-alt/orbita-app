// nova-prueba <modelo.gguf> <n_ctx> <hilos> <gramatica.txt> <carpeta>
// Contesta, con la gramática de la app, a cada carpeta/pN.txt y deja la respuesta en oN.txt y sus tiempos en iN.txt.
#include "nova_llm.h"
#include <cstdio>
#include <fstream>
#include <sstream>
#include <string>

static std::string slurp(const std::string & p) { std::ifstream f(p, std::ios::binary); std::stringstream s; s << f.rdbuf(); return s.str(); }

int main(int argc, char ** argv) {
    if (argc < 6) { fprintf(stderr, "uso: nova-prueba modelo n_ctx hilos gramatica carpeta\n"); return 2; }
    std::string err;
    NovaLlm * h = nova_load(argv[1], atoi(argv[2]), atoi(argv[3]), err);
    if (!h) { fprintf(stderr, "no carga: %s\n", err.c_str()); return 1; }
    const std::string grammar = slurp(argv[4]);
    const std::string dir = argv[5];
    for (int i = 0;; i++) {
        std::ifstream t(dir + "/p" + std::to_string(i) + ".txt");
        if (!t.good()) break;
        const std::string prompt = slurp(dir + "/p" + std::to_string(i) + ".txt");
        std::string e;
        const std::string out = nova_complete(h, prompt, grammar, 110, 0.5f, 0.9f, 1234u + i, e);
        std::ofstream(dir + "/o" + std::to_string(i) + ".txt", std::ios::binary) << out;
        std::ofstream(dir + "/i" + std::to_string(i) + ".txt", std::ios::binary) << nova_info(h) << "\n" << e;
        fprintf(stderr, "%d %s %s\n", i, nova_info(h).c_str(), e.c_str());
    }
    nova_free(h);
    return 0;
}
