import { ArrowRight } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Container } from "@/components/brand";
import { LINKS } from "@/components/brand-links";
import { withBase } from "@/lib/site-url";
import { usePages } from "@/content/use-pages";

export function CallToAction() {
  const { CTA_SECTION: t } = usePages();
  return (
    <section className="py-20">
      <Container>
        {/* T1269: a neutral band in the hub's grammar, not a permanent dark panel. */}
        <div className="rounded-3xl border border-border bg-muted px-6 py-16 text-center">
          <h2 className="text-3xl font-extrabold tracking-tight text-foreground sm:text-4xl">
            {t.title}
          </h2>
          <p className="mx-auto mt-3 max-w-lg text-base text-muted-foreground sm:text-lg">
            {t.body}
          </p>
          <div className="mt-8 flex flex-wrap justify-center gap-3">
            <Button asChild size="lg">
              <a href={LINKS.docs}>
                {`${t.docsCta} `}<ArrowRight className="size-4" />
              </a>
            </Button>
            <Button asChild size="lg" variant="outline">
              <a href={withBase("/#playground")}>{t.tryCta}</a>
            </Button>
          </div>
        </div>
      </Container>
    </section>
  );
}
